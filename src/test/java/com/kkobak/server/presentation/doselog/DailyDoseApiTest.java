package com.kkobak.server.presentation.doselog;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.kkobak.server.TestcontainersConfiguration;
import com.kkobak.server.domain.medication.DosingType;
import com.kkobak.server.domain.medication.MealTiming;
import com.kkobak.server.domain.medication.Medication;
import com.kkobak.server.domain.medication.MedicationRepository;
import com.kkobak.server.domain.medication.Regimen;
import com.kkobak.server.domain.user.User;
import com.kkobak.server.domain.user.UserRepository;
import com.kkobak.server.presentation.ApiTestSupport;

/**
 * 날짜별 복용 현황 API.
 * 화면이 "그 날짜에 활성인 약"을 받아 그 안에서 기록을 찾던 방식에서는, 요법 기간이 바뀌면
 * 기록이 멀쩡히 남아도 짝지을 약이 없어 사라졌다. 서버가 합쳐 주면 그런 기록이 버려지지 않는다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class DailyDoseApiTest extends ApiTestSupport {

    private static final Instant NOW = Instant.parse("2026-11-01T00:00:00Z");

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MedicationRepository medicationRepository;

    private MockMvc mockMvc;
    private Long myUserId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).apply(springSecurity()).build();
        myUserId = userRepository.save(new User("me@example.com", "나", "sub-me", NOW)).getId();
    }

    // 약 하나 + 요법 하나를 만들고, 그 요법을 돌려준다
    private Regimen saveRegimen(Long userId, String name, LocalDate startDate, LocalDate endDate,
                                LocalTime... times) {
        Medication medication = new Medication(userId, name, "1정", MealTiming.AFTER_MEAL, NOW);
        Regimen regimen = medication.addRegimen(DosingType.SCHEDULED, startDate, endDate, NOW);
        regimen.replaceScheduleTimes(Arrays.asList(times), NOW);
        return medicationRepository.save(medication).getRegimens().get(0);
    }

    private ResultActions getDaily(Long userId, String date) throws Exception {
        return mockMvc.perform(get("/api/dose-logs/daily")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .param("date", date));
    }

    private ResultActions checkDose(Long userId, Long scheduleId, String date) throws Exception {
        String json = "{\"scheduleId\": " + scheduleId + ", \"scheduledDate\": \"" + date + "\"}";
        return mockMvc.perform(put("/api/dose-logs")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions removeMedication(Long userId, Long medicationId) throws Exception {
        return mockMvc.perform(delete("/api/medications/" + medicationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(userId)));
    }

    /**
     * B2 의 핵심을 한 응답에서 확인한다.
     * 잡는 버그: 약을 제거했는데 (1) 오늘 예정이 계속 뜨거나, (2) 이미 남긴 기록까지 사라지는 것.
     */
    @Test
    void 제거한_약은_예정이_사라지고_남긴_기록만_medicationRemoved로_나온다() throws Exception {
        Regimen regimen = saveRegimen(myUserId, "감기약", LocalDate.of(2026, 11, 1), null,
                LocalTime.of(8, 0), LocalTime.of(20, 0));
        Long morningScheduleId = regimen.getSchedules().get(0).getId();
        Long medicationId = regimen.getMedication().getId();
        checkDose(myUserId, morningScheduleId, "2026-11-15").andExpect(status().isOk());

        removeMedication(myUserId, medicationId).andExpect(status().isOk());

        // 08:00 은 먹은 기록이 있어서 남고, 20:00 은 예정뿐이라 사라진다
        getDaily(myUserId, "2026-11-15")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(hasSize(1)))
                .andExpect(jsonPath("$.data[0].time").value("08:00"))
                .andExpect(jsonPath("$.data[0].takenAt").exists())
                .andExpect(jsonPath("$.data[0].medicationRemoved").value(true));

        // 아직 아무것도 안 찍은 날짜는 통째로 비어 있다
        getDaily(myUserId, "2026-11-16")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(hasSize(0)));
    }

    // 제거하지 않은 약은 medicationRemoved 가 false 다 (기본값이 true 로 뒤집히면 홈이 통째로 빈다)
    @Test
    void 제거하지_않은_약은_medicationRemoved가_false다() throws Exception {
        saveRegimen(myUserId, "혈압약", LocalDate.of(2026, 11, 1), null, LocalTime.of(8, 0));

        getDaily(myUserId, "2026-11-15")
                .andExpect(jsonPath("$.data[0].medicationRemoved").value(false));
    }

    // 잡는 버그: 아직 안 먹은 복용 시간이 응답에서 빠지는 것 (화면에 '오늘 할 일'이 안 보인다)
    @Test
    void 아직_안_먹은_복용_시간도_약_이름과_함께_나온다() throws Exception {
        saveRegimen(myUserId, "혈압약", LocalDate.of(2026, 11, 1), null,
                LocalTime.of(8, 0), LocalTime.of(20, 0));

        getDaily(myUserId, "2026-11-15")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(hasSize(2)))
                .andExpect(jsonPath("$.data[0].medicationName").value("혈압약"))
                .andExpect(jsonPath("$.data[0].time").value("08:00"))
                .andExpect(jsonPath("$.data[0].takenAt").value(nullValue()))
                .andExpect(jsonPath("$.data[0].doseLogId").value(nullValue()))
                .andExpect(jsonPath("$.data[1].time").value("20:00"));
    }

    // 잡는 버그: 복용 시간을 "08:00:00" 으로 내려보내는 것 (프론트가 "08:00" 과 못 맞춰 한 번 겪은 버그)
    @Test
    void 복용_시간은_HH_mm_형식이다() throws Exception {
        saveRegimen(myUserId, "혈압약", LocalDate.of(2026, 11, 1), null, LocalTime.of(8, 0));

        getDaily(myUserId, "2026-11-15").andExpect(jsonPath("$.data[0].time").value("08:00"));
    }

    // 잡는 버그: 체크했는데 응답에 복용 시각이 안 붙는 것
    @Test
    void 체크한_복용_시간에는_복용_시각과_기록_id가_붙는다() throws Exception {
        Regimen regimen = saveRegimen(myUserId, "혈압약", LocalDate.of(2026, 11, 1), null, LocalTime.of(8, 0));
        Long scheduleId = regimen.getSchedules().get(0).getId();
        checkDose(myUserId, scheduleId, "2026-11-15").andExpect(status().isOk());

        getDaily(myUserId, "2026-11-15")
                .andExpect(jsonPath("$.data").value(hasSize(1)))
                .andExpect(jsonPath("$.data[0].takenAt").isNotEmpty())
                .andExpect(jsonPath("$.data[0].doseLogId").isNotEmpty())
                .andExpect(jsonPath("$.data[0].checkedBy").value(myUserId.intValue()));
    }

    /**
     * 이 API 를 만든 이유. 11월에 먹은 약의 요법 기간을 12월로 옮겨도 11월 기록이 남아야 한다.
     * 예전 방식(활성 약 목록에서 기록 찾기)이면 11월에는 활성인 약이 없어서 기록이 통째로 사라졌다.
     */
    @Test
    void 요법_기간을_옮겨도_과거_복용_기록은_조회된다() throws Exception {
        Regimen regimen = saveRegimen(myUserId, "감기약", LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 10),
                LocalTime.of(8, 0));
        Long scheduleId = regimen.getSchedules().get(0).getId();
        checkDose(myUserId, scheduleId, "2026-11-06").andExpect(status().isOk());

        // 같은 요법의 기간을 12월로 옮긴다 (예전에는 이 순간 11/06 기록이 화면에서 사라졌다)
        regimen.updatePeriod(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 13), NOW);
        medicationRepository.flush();

        getDaily(myUserId, "2026-11-06")
                .andExpect(jsonPath("$.data").value(hasSize(1)))
                .andExpect(jsonPath("$.data[0].medicationName").value("감기약"))
                .andExpect(jsonPath("$.data[0].takenAt").isNotEmpty());
    }

    // 잡는 버그: 두 쿼리를 합치면서 같은 기록이 두 번 나오는 것
    @Test
    void 체크한_기록이_중복으로_나오지_않는다() throws Exception {
        Regimen regimen = saveRegimen(myUserId, "혈압약", LocalDate.of(2026, 11, 1), null,
                LocalTime.of(8, 0), LocalTime.of(20, 0));
        checkDose(myUserId, regimen.getSchedules().get(0).getId(), "2026-11-15").andExpect(status().isOk());
        checkDose(myUserId, regimen.getSchedules().get(1).getId(), "2026-11-15").andExpect(status().isOk());

        getDaily(myUserId, "2026-11-15").andExpect(jsonPath("$.data").value(hasSize(2)));
    }

    // 잡는 버그: 남의 복용 현황이 보이는 것
    @Test
    void 남의_복용_현황은_보이지_않는다() throws Exception {
        Long otherUserId = userRepository.save(new User("other@example.com", "남", "sub-other", NOW)).getId();
        saveRegimen(otherUserId, "남의약", LocalDate.of(2026, 11, 1), null, LocalTime.of(9, 0));
        saveRegimen(myUserId, "내약", LocalDate.of(2026, 11, 1), null, LocalTime.of(8, 0));

        getDaily(myUserId, "2026-11-15")
                .andExpect(jsonPath("$.data").value(hasSize(1)))
                .andExpect(jsonPath("$.data[0].medicationName").value("내약"));
    }

    // 경계값: 복용 기간 밖 날짜에는 먹을 것이 없다 (기록도 없으면 빈 배열)
    @Test
    void 복용_기간_밖_날짜는_빈_배열이다() throws Exception {
        saveRegimen(myUserId, "감기약", LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 10), LocalTime.of(8, 0));

        getDaily(myUserId, "2026-11-11").andExpect(jsonPath("$.data").value(hasSize(0)));
    }

    // 잡는 버그: 같은 약의 요법이 여럿일 때 그날 해당하는 요법만 나와야 한다
    @Test
    void 같은_약에_요법이_둘이면_그_날짜에_해당하는_요법만_나온다() throws Exception {
        Medication medication = new Medication(myUserId, "감기약", "1정", MealTiming.NONE, NOW);
        medication.addRegimen(DosingType.SCHEDULED, LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 10), NOW)
                .replaceScheduleTimes(Arrays.asList(LocalTime.of(8, 0), LocalTime.of(20, 0)), NOW);
        medication.addRegimen(DosingType.SCHEDULED, LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 13), NOW)
                .replaceScheduleTimes(Arrays.asList(LocalTime.of(9, 0)), NOW);
        medicationRepository.save(medication);

        getDaily(myUserId, "2026-11-06")
                .andExpect(jsonPath("$.data").value(hasSize(2)))
                .andExpect(jsonPath("$.data[0].time").value("08:00"));

        getDaily(myUserId, "2026-12-09")
                .andExpect(jsonPath("$.data").value(hasSize(1)))
                .andExpect(jsonPath("$.data[0].time").value("09:00"));
    }
}
