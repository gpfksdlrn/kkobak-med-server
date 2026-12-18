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
 * 복용 체크 취소 API.
 * 체크 취소가 없으면 잘못 누른 기록을 고칠 방법이 아예 없다 (기록 페이지는 읽기 전용).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class DoseLogUncheckApiTest extends ApiTestSupport {

    private static final Instant NOW = Instant.parse("2026-11-01T00:00:00Z");
    private static final String TODAY = "2026-11-15";

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MedicationRepository medicationRepository;

    private MockMvc mockMvc;
    private Long myUserId;
    private Long otherUserId;
    private Long myScheduleId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).apply(springSecurity()).build();
        myUserId = userRepository.save(new User("me@example.com", "나", "sub-me", NOW)).getId();
        otherUserId = userRepository.save(new User("other@example.com", "남", "sub-other", NOW)).getId();
        myScheduleId = saveScheduleOf(myUserId);
    }

    private Long saveScheduleOf(Long userId) {
        Medication medication = new Medication(userId, "타이레놀", null, MealTiming.NONE, NOW);
        Regimen regimen = medication.addRegimen(DosingType.SCHEDULED,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), NOW);
        regimen.replaceScheduleTimes(Arrays.asList(LocalTime.of(8, 0)), NOW);
        return medicationRepository.save(medication).getRegimens().get(0).getSchedules().get(0).getId();
    }

    private ResultActions checkDose(Long userId, Long scheduleId, String date) throws Exception {
        String json = "{\"scheduleId\": " + scheduleId + ", \"scheduledDate\": \"" + date + "\"}";
        return mockMvc.perform(put("/api/dose-logs")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions uncheckDose(Long userId, Long scheduleId, String date) throws Exception {
        return mockMvc.perform(delete("/api/dose-logs")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .param("scheduleId", String.valueOf(scheduleId))
                .param("scheduledDate", date));
    }

    private ResultActions getDoseLogs(Long userId, String date) throws Exception {
        return mockMvc.perform(get("/api/dose-logs")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .param("date", date));
    }

    // 잡는 버그: 취소가 기록을 안 지워서 여전히 '복용 완료'로 보이는 것
    @Test
    void 체크한_뒤_취소하면_그_날짜의_복용_기록이_사라진다() throws Exception {
        checkDose(myUserId, myScheduleId, TODAY).andExpect(status().isOk());
        getDoseLogs(myUserId, TODAY).andExpect(jsonPath("$.data").value(hasSize(1)));

        uncheckDose(myUserId, myScheduleId, TODAY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(nullValue()));

        getDoseLogs(myUserId, TODAY).andExpect(jsonPath("$.data").value(hasSize(0)));
    }

    // 잡는 버그: 취소를 두 번 누르면 404 나 500 이 나는 것 ("이미 취소됨"은 에러가 아니다)
    @Test
    void 기록이_없는데_취소해도_성공한다() throws Exception {
        uncheckDose(myUserId, myScheduleId, TODAY).andExpect(status().isOk());
        uncheckDose(myUserId, myScheduleId, TODAY).andExpect(status().isOk());

        getDoseLogs(myUserId, TODAY).andExpect(jsonPath("$.data").value(hasSize(0)));
    }

    // 잡는 버그: 취소한 뒤 다시 체크가 안 되는 것 (지운 자리에 다시 못 넣으면 UNIQUE 충돌)
    @Test
    void 취소한_뒤_다시_체크할_수_있다() throws Exception {
        checkDose(myUserId, myScheduleId, TODAY).andExpect(status().isOk());
        uncheckDose(myUserId, myScheduleId, TODAY).andExpect(status().isOk());

        checkDose(myUserId, myScheduleId, TODAY).andExpect(status().isOk());

        getDoseLogs(myUserId, TODAY).andExpect(jsonPath("$.data").value(hasSize(1)));
    }

    // 잡는 버그: 남의 기록을 취소할 수 있는 것. 403 이 아니라 404 로 응답해야 존재 여부가 새지 않는다
    @Test
    void 남의_복용_시간은_취소할_수_없고_그_기록도_남는다() throws Exception {
        checkDose(myUserId, myScheduleId, TODAY).andExpect(status().isOk());

        uncheckDose(otherUserId, myScheduleId, TODAY)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SCHEDULE_NOT_FOUND"));

        getDoseLogs(myUserId, TODAY).andExpect(jsonPath("$.data").value(hasSize(1)));
    }

    // 잡는 버그: 다른 날짜의 기록까지 같이 지우는 것
    @Test
    void 취소는_그_날짜의_기록만_지운다() throws Exception {
        checkDose(myUserId, myScheduleId, TODAY).andExpect(status().isOk());
        checkDose(myUserId, myScheduleId, "2026-11-16").andExpect(status().isOk());

        uncheckDose(myUserId, myScheduleId, TODAY).andExpect(status().isOk());

        getDoseLogs(myUserId, TODAY).andExpect(jsonPath("$.data").value(hasSize(0)));
        getDoseLogs(myUserId, "2026-11-16").andExpect(jsonPath("$.data").value(hasSize(1)));
    }

    // 잡는 버그: 복용 기간 밖 날짜 검사를 체크에만 걸고 취소에는 빠뜨리는 것
    @Test
    void 복용_기간이_아닌_날짜는_취소도_400이다() throws Exception {
        uncheckDose(myUserId, myScheduleId, "2026-12-01")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("DOSE_DATE_OUT_OF_PERIOD"));
    }
}
