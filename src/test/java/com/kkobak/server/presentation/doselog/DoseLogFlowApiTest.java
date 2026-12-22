package com.kkobak.server.presentation.doselog;

import java.time.Instant;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;
import com.kkobak.server.TestcontainersConfiguration;
import com.kkobak.server.presentation.ApiTestSupport;
import com.kkobak.server.domain.user.User;
import com.kkobak.server.domain.user.UserRepository;

import jakarta.persistence.EntityManager;

// 사용자가 화면에서 하는 순서 그대로 API 를 이어서 호출한다. (버그 노트 3번: API 별 테스트만으로는 놓친 흐름 버그)
// 약은 도메인 객체로 직접 만들지 않고 반드시 API 로 만들어서, "응답에 다음 API 에 필요한 id 가 들어 있는가"까지 검증한다.
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class DoseLogFlowApiTest extends ApiTestSupport {

    private static final Instant USER_CREATED_AT = Instant.parse("2026-11-01T00:00:00Z");

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    private MockMvc mockMvc;
    private Long myUserId;
    private Long otherUserId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).apply(springSecurity()).build();
        myUserId = userRepository.save(new User("flow-me@example.com", "나", "sub-flow-me", USER_CREATED_AT)).getId();
        otherUserId = userRepository.save(new User("flow-other@example.com", "남", "sub-flow-other", USER_CREATED_AT)).getId();
    }

    private String regimenJson(String startDate, String endDate, String times) {
        String endDateValue = endDate == null ? "null" : "\"" + endDate + "\"";
        return "{\"dosingType\": \"SCHEDULED\","
                + "\"startDate\": \"" + startDate + "\", \"endDate\": " + endDateValue + ","
                + "\"times\": [" + times + "]}";
    }

    // 화면이 하는 순서 그대로: 약을 먼저 등록하고, 그 약에 복용 요법을 더한다. 약 id 를 돌려준다.
    private Long createMedication(Long userId, String startDate, String endDate, String times) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/medications")
                        .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"타이레놀\", \"dosageText\": \"1정\", \"mealTiming\": \"AFTER_MEAL\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Number medicationId = JsonPath.read(created.getResponse().getContentAsString(), "$.data.id");

        mockMvc.perform(post("/api/medications/" + medicationId.longValue() + "/regimens")
                        .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(regimenJson(startDate, endDate, times)))
                .andExpect(status().isCreated());
        return medicationId.longValue();
    }

    // 약 상세에서 요법 id 를 꺼낸다 (이 테스트의 약은 요법이 하나뿐이다)
    private Long regimenIdOf(Long userId, Long medicationId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/medications/" + medicationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(userId)))
                .andExpect(status().isOk())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.data.regimens[0].id");
        return id.longValue();
    }

    private ResultActions updateRegimen(Long userId, Long regimenId, String json) throws Exception {
        return mockMvc.perform(put("/api/regimens/" + regimenId)
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    // 화면이 하는 것처럼 약 목록에서 "그날 복용 중인 약"의 복용 시간 id 를 꺼낸다.
    // 목록은 이제 약을 걸러 주지 않고 status 로 알려주므로, 복용 중(ONGOING)인 약만 골라서 본다.
    private Long scheduleIdAt(Long userId, String date, String time) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/medications")
                        .header(HttpHeaders.AUTHORIZATION, bearer(userId)).param("date", date))
                .andExpect(status().isOk())
                .andReturn();
        List<Number> ids = JsonPath.read(result.getResponse().getContentAsString(),
                "$.data[?(@.status=='ONGOING')].regimens[*].schedules[?(@.time=='" + time + "')].id");
        assertThat(ids).as("%s 에 복용 중인 약의 %s 복용 시간", date, time).hasSize(1);
        return ids.get(0).longValue();
    }

    private ResultActions checkDose(Long userId, Long scheduleId, String date) throws Exception {
        String json = "{\"scheduleId\": " + scheduleId + ", \"scheduledDate\": \"" + date + "\"}";
        return mockMvc.perform(put("/api/dose-logs")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void 약_등록_후_목록에서_받은_복용_시간_id로_체크하고_날짜별로_다시_조회할_수_있다() throws Exception {
        createMedication(myUserId, "2026-11-01", null, "\"08:00\", \"20:00\"");

        Long eveningScheduleId = scheduleIdAt(myUserId, "2026-11-15", "20:00");
        checkDose(myUserId, eveningScheduleId, "2026-11-15")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.scheduleId").value(eveningScheduleId));
        flushAndClear();

        // 저녁만 체크했으므로 그날 기록은 저녁 하나뿐이다 (아침은 기록 없음 = 아직 안 먹음)
        mockMvc.perform(get("/api/dose-logs").header(HttpHeaders.AUTHORIZATION, bearer(myUserId)).param("date", "2026-11-15"))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].scheduleId").value(eveningScheduleId))
                .andExpect(jsonPath("$.data[0].takenAt").exists());
    }

    // 남의 복용 시간이면 날짜가 기간 밖이어도 404 여야 한다.
    // 400(기간 아님)이 먼저 나가면, 남의 약의 복용 기간이 어떤지 알려주는 셈이다.
    @Test
    void 남의_복용_시간에_기간_밖_날짜로_체크해도_400이_아니라_404를_응답한다() throws Exception {
        createMedication(otherUserId, "2026-11-01", "2026-11-30", "\"08:00\"");
        Long othersScheduleId = scheduleIdAt(otherUserId, "2026-11-15", "08:00");

        checkDose(myUserId, othersScheduleId, "2030-01-01")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SCHEDULE_NOT_FOUND"));
    }

    @Test
    void 남의_복용_시간을_체크하려다_막혀도_남의_기록은_생기지_않는다() throws Exception {
        createMedication(otherUserId, "2026-11-01", null, "\"08:00\"");
        Long othersScheduleId = scheduleIdAt(otherUserId, "2026-11-15", "08:00");

        checkDose(myUserId, othersScheduleId, "2026-11-15").andExpect(status().isNotFound());
        flushAndClear();

        mockMvc.perform(get("/api/dose-logs").header(HttpHeaders.AUTHORIZATION, bearer(otherUserId)).param("date", "2026-11-15"))
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    @Test
    void 종료일_당일은_체크되고_종료일_다음날은_400이다() throws Exception {
        createMedication(myUserId, "2026-11-01", "2026-11-30", "\"08:00\"");
        Long scheduleId = scheduleIdAt(myUserId, "2026-11-30", "08:00");

        checkDose(myUserId, scheduleId, "2026-11-30").andExpect(status().isOk());
        checkDose(myUserId, scheduleId, "2026-12-01")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("DOSE_DATE_OUT_OF_PERIOD"));
    }

    @Test
    void 시작일_당일은_체크되고_시작일_전날은_400이다() throws Exception {
        createMedication(myUserId, "2026-11-10", null, "\"08:00\"");
        Long scheduleId = scheduleIdAt(myUserId, "2026-11-10", "08:00");

        checkDose(myUserId, scheduleId, "2026-11-10").andExpect(status().isOk());
        checkDose(myUserId, scheduleId, "2026-11-09")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("DOSE_DATE_OUT_OF_PERIOD"));
    }

    // 회귀: "안 바뀐 시간의 dose_logs 가 CASCADE 로 지워지면 안 된다" (프로젝트 결정사항)를 API 흐름 전체로 확인한다.
    // 프론트가 "08:00" 대신 "08:00:00" 으로 보내도 같은 시간으로 보아야 기록이 유지된다 (버그 노트 2번).
    @Test
    void 요법을_수정해도_안_바뀐_시간의_복용_기록은_남고_빠진_시간의_기록만_사라진다() throws Exception {
        Long medicationId = createMedication(myUserId, "2026-11-01", null, "\"08:00\", \"20:00\"");
        Long regimenId = regimenIdOf(myUserId, medicationId);
        Long morningScheduleId = scheduleIdAt(myUserId, "2026-11-15", "08:00");
        Long eveningScheduleId = scheduleIdAt(myUserId, "2026-11-15", "20:00");
        checkDose(myUserId, morningScheduleId, "2026-11-15").andExpect(status().isOk());
        checkDose(myUserId, eveningScheduleId, "2026-11-15").andExpect(status().isOk());
        flushAndClear();

        // 20:00 을 빼고 12:30 을 추가, 08:00 은 "08:00:00" 형태로 보낸다
        updateRegimen(myUserId, regimenId, regimenJson("2026-11-01", null, "\"08:00:00\", \"12:30\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.schedules", hasSize(2)));
        flushAndClear();

        // 아침 복용 시간은 같은 id 로 유지되고 기록도 남아 있다
        assertThat(scheduleIdAt(myUserId, "2026-11-15", "08:00")).isEqualTo(morningScheduleId);
        mockMvc.perform(get("/api/dose-logs").header(HttpHeaders.AUTHORIZATION, bearer(myUserId)).param("date", "2026-11-15"))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].scheduleId").value(morningScheduleId));
    }

    @Test
    void 요법을_수정하면_새로_생긴_복용_시간으로_바로_체크할_수_있다() throws Exception {
        Long medicationId = createMedication(myUserId, "2026-11-01", null, "\"08:00\"");
        Long regimenId = regimenIdOf(myUserId, medicationId);
        MvcResult updated = updateRegimen(myUserId, regimenId, regimenJson("2026-11-01", null, "\"08:00\", \"12:30\""))
                .andExpect(status().isOk())
                .andReturn();
        List<Number> newScheduleIds = JsonPath.read(updated.getResponse().getContentAsString(),
                "$.data.schedules[?(@.time=='12:30')].id");
        assertThat(newScheduleIds).hasSize(1);

        checkDose(myUserId, newScheduleIds.get(0).longValue(), "2026-11-15").andExpect(status().isOk());
    }

    // 이 기능의 핵심 흐름: 약을 치우면 오늘 할 일에서는 빠지지만 지난 복용 기록에는 남는다.
    @Test
    void 약을_치우면_오늘_할_일에서_빠지고_지난_복용_기록에는_남는다() throws Exception {
        Long medicationId = createMedication(myUserId, "2026-11-01", null, "\"08:00\"");
        Long scheduleId = scheduleIdAt(myUserId, "2026-11-15", "08:00");
        checkDose(myUserId, scheduleId, "2026-11-15").andExpect(status().isOk());
        flushAndClear();

        mockMvc.perform(delete("/api/medications/" + medicationId).header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(status().isOk());
        flushAndClear();

        // 복용 기록은 남는다 (치운 약의 과거 기록은 보존)
        mockMvc.perform(get("/api/dose-logs").header(HttpHeaders.AUTHORIZATION, bearer(myUserId)).param("date", "2026-11-15"))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].scheduleId").value(scheduleId));
        // 그날 복용 현황에도 기록은 남지만, 치웠으므로 더 체크할 수는 없다
        mockMvc.perform(get("/api/dose-logs/daily").header(HttpHeaders.AUTHORIZATION, bearer(myUserId)).param("date", "2026-11-15"))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].takenAt").exists());
        checkDose(myUserId, scheduleId, "2026-11-15").andExpect(status().isNotFound());

        // 아직 체크하지 않은 날짜에는 예정 자체가 뜨지 않는다
        mockMvc.perform(get("/api/dose-logs/daily").header(HttpHeaders.AUTHORIZATION, bearer(myUserId)).param("date", "2026-11-16"))
                .andExpect(jsonPath("$.data", hasSize(0)));
    }
}
