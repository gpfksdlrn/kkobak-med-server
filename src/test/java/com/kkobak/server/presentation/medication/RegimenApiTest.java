package com.kkobak.server.presentation.medication;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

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
import com.kkobak.server.domain.user.User;
import com.kkobak.server.domain.user.UserRepository;
import com.kkobak.server.presentation.ApiTestSupport;

/**
 * 복약 요법 API 를 HTTP 부터 DB 까지 검증한다.
 * 약 등록과 요법 등록이 나뉘면서 복용 기간·복용 시간 규칙이 전부 이쪽으로 왔다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class RegimenApiTest extends ApiTestSupport {

    private static final Instant USER_CREATED_AT = Instant.parse("2026-11-01T00:00:00Z");

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

    private MockMvc mockMvc;
    private Long myUserId;
    private Long otherUserId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).apply(springSecurity()).build();
        myUserId = userRepository.save(new User("me@example.com", "나", "sub-me", USER_CREATED_AT)).getId();
        otherUserId = userRepository.save(new User("other@example.com", "남", "sub-other", USER_CREATED_AT)).getId();
    }

    private String regimenJson(String dosingType, String startDate, String endDate, String times) {
        String endDateValue = endDate == null ? "null" : "\"" + endDate + "\"";
        return "{"
                + "\"dosingType\": \"" + dosingType + "\","
                + "\"startDate\": \"" + startDate + "\","
                + "\"endDate\": " + endDateValue + ","
                + "\"times\": [" + times + "]"
                + "}";
    }

    private Long createMedicationAndGetId(Long userId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/medications")
                        .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"타이레놀\", \"dosageText\": \"1정\", \"mealTiming\": \"AFTER_MEAL\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
        return id.longValue();
    }

    private ResultActions createRegimen(Long userId, Long medicationId, String json) throws Exception {
        return mockMvc.perform(post("/api/medications/" + medicationId + "/regimens")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    // 요법을 하나 만들고 그 요법 id 를 돌려준다
    private Long createRegimenAndGetId(Long userId, Long medicationId, String json) throws Exception {
        MvcResult result = createRegimen(userId, medicationId, json).andExpect(status().isCreated()).andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
        return id.longValue();
    }

    private ResultActions updateRegimen(Long userId, Long regimenId, String json) throws Exception {
        return mockMvc.perform(put("/api/regimens/" + regimenId)
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    @Test
    void 요법을_등록하면_201과_복용_시간_id까지_응답한다() throws Exception {
        Long medicationId = createMedicationAndGetId(myUserId);

        createRegimen(myUserId, medicationId, regimenJson("SCHEDULED", "2026-11-01", "2026-11-30", "\"20:00\", \"08:00\""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(notNullValue()))
                .andExpect(jsonPath("$.data.dosingType").value("SCHEDULED"))
                .andExpect(jsonPath("$.data.endDate").value("2026-11-30"))
                .andExpect(jsonPath("$.data.schedules[*].time", contains("08:00", "20:00")))
                .andExpect(jsonPath("$.data.schedules[0].id").value(notNullValue()));
    }

    // 잡는 버그: 필요시 복용(PRN)인데 복용 시간이 생겨서, 먹지도 않을 예정이 홈 화면에 뜨는 것
    @Test
    void 필요시_복용_요법은_복용_시간_없이_등록된다() throws Exception {
        Long medicationId = createMedicationAndGetId(myUserId);

        createRegimen(myUserId, medicationId, regimenJson("AS_NEEDED", "2026-11-01", null, ""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.dosingType").value("AS_NEEDED"))
                .andExpect(jsonPath("$.data.endDate").value(nullValue()))
                .andExpect(jsonPath("$.data.schedules", hasSize(0)));
    }

    @Test
    void 정해진_시간_복용인데_복용_시간이_없으면_400을_응답한다() throws Exception {
        Long medicationId = createMedicationAndGetId(myUserId);

        createRegimen(myUserId, medicationId, regimenJson("SCHEDULED", "2026-11-01", null, ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_DOSING_TIMES"));
    }

    // 잡는 버그: PRN 에 시간을 같이 보내면 조용히 저장되는 것
    @Test
    void 필요시_복용인데_복용_시간을_보내면_400을_응답한다() throws Exception {
        Long medicationId = createMedicationAndGetId(myUserId);

        createRegimen(myUserId, medicationId, regimenJson("AS_NEEDED", "2026-11-01", null, "\"08:00\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_DOSING_TIMES"));
    }

    @Test
    void 종료일이_시작일보다_빠르면_400을_응답한다() throws Exception {
        Long medicationId = createMedicationAndGetId(myUserId);

        createRegimen(myUserId, medicationId, regimenJson("SCHEDULED", "2026-11-10", "2026-11-01", "\"08:00\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_MEDICATION_PERIOD"))
                .andExpect(jsonPath("$.error.message").value("종료일은 시작일보다 빠를 수 없습니다."));
    }

    @Test
    void 시간_형식이_틀리면_400을_응답한다() throws Exception {
        Long medicationId = createMedicationAndGetId(myUserId);

        createRegimen(myUserId, medicationId, regimenJson("SCHEDULED", "2026-11-01", null, "\"25:99\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // 잡는 버그: 복용 시간을 전부 지웠다 다시 만들어서, 안 바뀐 시간의 복용 기록이 CASCADE 로 사라지는 것.
    // 여기서는 id 가 유지되는지로 본다 (id 가 바뀌었다 = 지웠다 다시 만들었다)
    @Test
    void 요법을_수정해도_안_바뀐_복용_시간의_id는_그대로다() throws Exception {
        Long medicationId = createMedicationAndGetId(myUserId);
        MvcResult created = createRegimen(myUserId, medicationId,
                        regimenJson("SCHEDULED", "2026-11-01", null, "\"08:00\", \"20:00\""))
                .andExpect(status().isCreated())
                .andReturn();
        Number keptScheduleId = JsonPath.read(created.getResponse().getContentAsString(), "$.data.schedules[0].id");
        Number regimenId = JsonPath.read(created.getResponse().getContentAsString(), "$.data.id");

        // 20:00 을 빼고 12:30 을 더한다. 08:00 은 그대로 둔다.
        updateRegimen(myUserId, regimenId.longValue(),
                        regimenJson("SCHEDULED", "2026-11-02", "2026-11-20", "\"08:00\", \"12:30\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.startDate").value("2026-11-02"))
                .andExpect(jsonPath("$.data.endDate").value("2026-11-20"))
                .andExpect(jsonPath("$.data.schedules[*].time", contains("08:00", "12:30")))
                .andExpect(jsonPath("$.data.schedules[0].id").value(keptScheduleId.intValue()))
                // 새로 추가된 12:30 에도 id 가 있어야 바로 복용 체크를 할 수 있다
                .andExpect(jsonPath("$.data.schedules[1].id").value(notNullValue()));
    }

    // 잡는 버그: 12월 요법을 고쳤는데 11월 요법의 복용 시간까지 바뀌는 것
    @Test
    void 요법을_수정해도_같은_약의_다른_요법은_바뀌지_않는다() throws Exception {
        Long medicationId = createMedicationAndGetId(myUserId);
        Long novemberRegimenId = createRegimenAndGetId(myUserId, medicationId,
                regimenJson("SCHEDULED", "2026-11-05", "2026-11-10", "\"08:00\""));
        createRegimen(myUserId, medicationId, regimenJson("SCHEDULED", "2026-12-08", "2026-12-13", "\"09:00\""))
                .andExpect(status().isCreated());

        updateRegimen(myUserId, novemberRegimenId, regimenJson("SCHEDULED", "2026-11-05", "2026-11-10", "\"07:00\""))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/medications/" + medicationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(myUserId))
                        .param("date", "2026-12-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.regimens", hasSize(2)))
                .andExpect(jsonPath("$.data.regimens[0].schedules[*].time", contains("07:00")))
                .andExpect(jsonPath("$.data.regimens[1].schedules[*].time", contains("09:00")));
    }

    // 남의 약/요법은 403 이 아니라 "없음"으로 응답한다 (존재 여부를 노출하지 않으려고)
    @Test
    void 남의_약에는_요법을_등록할_수_없다() throws Exception {
        Long othersMedicationId = createMedicationAndGetId(otherUserId);

        createRegimen(myUserId, othersMedicationId, regimenJson("SCHEDULED", "2026-11-01", null, "\"08:00\""))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("MEDICATION_NOT_FOUND"));
    }

    @Test
    void 남의_요법은_수정할_수_없다() throws Exception {
        Long othersMedicationId = createMedicationAndGetId(otherUserId);
        Long othersRegimenId = createRegimenAndGetId(otherUserId, othersMedicationId,
                regimenJson("SCHEDULED", "2026-11-01", null, "\"08:00\""));

        updateRegimen(myUserId, othersRegimenId, regimenJson("SCHEDULED", "2026-11-01", null, "\"09:00\""))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("REGIMEN_NOT_FOUND"));
    }

    @Test
    void 없는_요법을_수정하면_404를_응답한다() throws Exception {
        updateRegimen(myUserId, 99999L, regimenJson("SCHEDULED", "2026-11-01", null, "\"08:00\""))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("REGIMEN_NOT_FOUND"));
    }

    @Test
    void Access_Token이_없으면_401을_응답한다() throws Exception {
        mockMvc.perform(put("/api/regimens/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(regimenJson("SCHEDULED", "2026-11-01", null, "\"08:00\"")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }
}
