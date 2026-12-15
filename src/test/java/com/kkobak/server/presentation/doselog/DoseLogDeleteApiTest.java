package com.kkobak.server.presentation.doselog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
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

import com.jayway.jsonpath.JsonPath;
import com.kkobak.server.TestcontainersConfiguration;
import com.kkobak.server.domain.doselog.DoseLog;
import com.kkobak.server.domain.doselog.DoseLogRepository;
import com.kkobak.server.domain.medication.DosingType;
import com.kkobak.server.domain.medication.MealTiming;
import com.kkobak.server.domain.medication.Medication;
import com.kkobak.server.domain.medication.MedicationRepository;
import com.kkobak.server.domain.medication.Regimen;
import com.kkobak.server.domain.user.User;
import com.kkobak.server.domain.user.UserRepository;
import com.kkobak.server.presentation.ApiTestSupport;

/**
 * 복용 기록 한 건 삭제 API.
 * 기록 화면에서 잘못 남은 기록을 고치는 유일한 길이다. 지우는 범위가 한 건으로 묶여 있는지가 핵심이라,
 * 요법·복용 시간·다른 기록이 남는지를 매번 함께 확인한다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class DoseLogDeleteApiTest extends ApiTestSupport {

    private static final Instant NOW = Instant.parse("2026-11-01T00:00:00Z");
    private static final String FIRST_DAY = "2026-11-15";
    private static final String SECOND_DAY = "2026-11-16";

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MedicationRepository medicationRepository;

    @Autowired
    private DoseLogRepository doseLogRepository;

    private MockMvc mockMvc;
    private Long myUserId;
    private Long otherUserId;
    private Regimen myRegimen;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).apply(springSecurity()).build();
        myUserId = userRepository.save(new User("me@example.com", "나", "sub-me", NOW)).getId();
        otherUserId = userRepository.save(new User("other@example.com", "남", "sub-other", NOW)).getId();
        myRegimen = saveRegimen(myUserId);
    }

    // 08:00, 20:00 두 번 먹는 11월 한 달짜리 요법
    private Regimen saveRegimen(Long userId) {
        Medication medication = new Medication(userId, "혈압약", "1정", MealTiming.AFTER_MEAL, NOW);
        Regimen regimen = medication.addRegimen(DosingType.SCHEDULED,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), NOW);
        regimen.replaceScheduleTimes(Arrays.asList(LocalTime.of(8, 0), LocalTime.of(20, 0)), NOW);
        return medicationRepository.save(medication).getOnlyRegimen();
    }

    private ResultActions checkDose(Long userId, Long scheduleId, String date) throws Exception {
        String json = "{\"scheduleId\": " + scheduleId + ", \"scheduledDate\": \"" + date + "\"}";
        return mockMvc.perform(put("/api/dose-logs")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    // 체크한 뒤 그 기록의 id 를 받아 온다
    private Long checkAndGetDoseLogId(Long scheduleId, String date) throws Exception {
        String body = checkDose(myUserId, scheduleId, date)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    private ResultActions deleteDoseLog(Long userId, Long doseLogId) throws Exception {
        return mockMvc.perform(delete("/api/dose-logs/" + doseLogId)
                .header(HttpHeaders.AUTHORIZATION, bearer(userId)));
    }

    private ResultActions getDaily(Long userId, String date) throws Exception {
        return mockMvc.perform(get("/api/dose-logs/daily")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .param("date", date));
    }

    private Long morningScheduleId() {
        return myRegimen.getSchedules().get(0).getId();
    }

    private Long eveningScheduleId() {
        return myRegimen.getSchedules().get(1).getId();
    }

    // 잡는 버그: 기록이 안 지워지거나, 지우고도 여전히 복용 완료로 보이는 것
    @Test
    void 복용_기록_한_건을_지우면_그_기록만_사라진다() throws Exception {
        Long doseLogId = checkAndGetDoseLogId(morningScheduleId(), FIRST_DAY);

        deleteDoseLog(myUserId, doseLogId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertThat(doseLogRepository.findByScheduleIdAndScheduledDate(morningScheduleId(),
                LocalDate.parse(FIRST_DAY))).isEmpty();
    }

    // 잡는 버그: 같은 요법의 다른 복용 시간 기록까지 함께 지우는 것
    @Test
    void 같은_날_다른_복용_시간의_기록은_남는다() throws Exception {
        Long morningLogId = checkAndGetDoseLogId(morningScheduleId(), FIRST_DAY);
        checkDose(myUserId, eveningScheduleId(), FIRST_DAY).andExpect(status().isOk());

        deleteDoseLog(myUserId, morningLogId).andExpect(status().isOk());

        assertThat(doseLogRepository.findByScheduleIdAndScheduledDate(eveningScheduleId(),
                LocalDate.parse(FIRST_DAY))).isPresent();
    }

    // 잡는 버그: 같은 복용 시간의 다른 날짜 기록까지 지우는 것
    @Test
    void 다른_날짜의_기록은_남는다() throws Exception {
        Long firstDayLogId = checkAndGetDoseLogId(morningScheduleId(), FIRST_DAY);
        checkDose(myUserId, morningScheduleId(), SECOND_DAY).andExpect(status().isOk());

        deleteDoseLog(myUserId, firstDayLogId).andExpect(status().isOk());

        assertThat(doseLogRepository.findByScheduleIdAndScheduledDate(morningScheduleId(),
                LocalDate.parse(SECOND_DAY))).isPresent();
    }

    // 잡는 버그: 기록을 지우면서 요법과 복용 시간까지 CASCADE 로 날리는 것
    @Test
    void 요법과_복용_시간은_그대로_남는다() throws Exception {
        Long doseLogId = checkAndGetDoseLogId(morningScheduleId(), FIRST_DAY);

        deleteDoseLog(myUserId, doseLogId).andExpect(status().isOk());

        // 복용 시간 두 칸이 그대로 있어야 다시 체크할 수 있다
        getDaily(myUserId, FIRST_DAY)
                .andExpect(jsonPath("$.data").value(hasSize(2)))
                .andExpect(jsonPath("$.data[0].time").value("08:00"))
                .andExpect(jsonPath("$.data[1].time").value("20:00"));
    }

    // 잡는 버그: 지운 뒤 다시 체크가 안 되는 것
    @Test
    void 지운_뒤_다시_체크할_수_있다() throws Exception {
        Long doseLogId = checkAndGetDoseLogId(morningScheduleId(), FIRST_DAY);
        deleteDoseLog(myUserId, doseLogId).andExpect(status().isOk());

        checkDose(myUserId, morningScheduleId(), FIRST_DAY).andExpect(status().isOk());

        assertThat(doseLogRepository.findByScheduleIdAndScheduledDate(morningScheduleId(),
                LocalDate.parse(FIRST_DAY))).isPresent();
    }

    // 잡는 버그: 남의 기록을 지울 수 있는 것. 403 이 아니라 404 여야 존재 여부가 새지 않는다
    @Test
    void 남의_복용_기록은_지울_수_없고_그대로_남는다() throws Exception {
        Long doseLogId = checkAndGetDoseLogId(morningScheduleId(), FIRST_DAY);

        deleteDoseLog(otherUserId, doseLogId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("DOSE_LOG_NOT_FOUND"));

        assertThat(doseLogRepository.findByScheduleIdAndScheduledDate(morningScheduleId(),
                LocalDate.parse(FIRST_DAY))).isPresent();
    }

    // 잡는 버그: 없는 기록에 대해 500 이 나는 것
    @Test
    void 없는_기록을_지우면_404다() throws Exception {
        deleteDoseLog(myUserId, 999999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("DOSE_LOG_NOT_FOUND"));
    }

    /**
     * 필요시 복용(PRN)은 복용 시간이 없어서(schedule_id NULL) 체크 취소로는 찾을 수 없다.
     * 이 API 가 필요한 진짜 이유라서, 기록을 직접 넣어 지워지는지 확인한다.
     */
    @Test
    void 복용_시간이_없는_기록도_지울_수_있다() throws Exception {
        DoseLog asNeededLog = doseLogRepository.save(
                new DoseLog(myRegimen.getId(), null, LocalDate.parse(FIRST_DAY), NOW));

        deleteDoseLog(myUserId, asNeededLog.getId()).andExpect(status().isOk());

        getDaily(myUserId, FIRST_DAY).andExpect(jsonPath("$.data").value(hasSize(2)));
    }
}
