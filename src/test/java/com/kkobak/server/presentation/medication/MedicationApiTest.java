package com.kkobak.server.presentation.medication;

import java.time.Instant;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

// 서버 전체를 띄우고(실제 DB 포함) HTTP 요청부터 DB 까지 한 번에 검증한다.
// @Transactional: 각 테스트가 끝나면 DB 변경을 되돌린다.
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class MedicationApiTest extends ApiTestSupport {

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

    // 약 등록/수정 요청: 약의 정체만 보낸다. 복용 기간과 시간은 요법 API 가 받는다.
    private String medicationJson(String name) {
        return "{"
                + "\"name\": \"" + name + "\","
                + "\"dosageText\": \"1정\","
                + "\"mealTiming\": \"AFTER_MEAL\""
                + "}";
    }

    private String regimenJson(String startDate, String endDate, String times) {
        String endDateValue = endDate == null ? "null" : "\"" + endDate + "\"";
        return "{"
                + "\"dosingType\": \"SCHEDULED\","
                + "\"startDate\": \"" + startDate + "\","
                + "\"endDate\": " + endDateValue + ","
                + "\"times\": [" + times + "]"
                + "}";
    }

    private ResultActions createRegimen(Long userId, Long medicationId, String json) throws Exception {
        return mockMvc.perform(post("/api/medications/" + medicationId + "/regimens")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions createMedication(Long userId, String json) throws Exception {
        return mockMvc.perform(post("/api/medications")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private Long createMedicationAndGetId(Long userId, String name) throws Exception {
        MvcResult result = createMedication(userId, medicationJson(name))
                .andExpect(status().isCreated())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
        return id.longValue();
    }

    // 약 + 요법 하나(08:00, 11월 한 달)까지 만들어 약 id 를 돌려준다
    private Long createMedicationWithRegimen(Long userId, String name, String startDate, String endDate)
            throws Exception {
        Long medicationId = createMedicationAndGetId(userId, name);
        createRegimen(userId, medicationId, regimenJson(startDate, endDate, "\"08:00\""))
                .andExpect(status().isCreated());
        return medicationId;
    }

    // 잡는 버그: 약 등록이 요법까지 만들어버려서, 요법을 따로 등록하면 빈 요법이 하나 더 생기는 것
    @Test
    void 약을_등록하면_201과_요법이_없는_약을_응답한다() throws Exception {
        createMedication(myUserId, medicationJson("타이레놀"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.error").value(nullValue()))
                .andExpect(jsonPath("$.data.id").exists())
                .andExpect(jsonPath("$.data.name").value("타이레놀"))
                .andExpect(jsonPath("$.data.mealTiming").value("AFTER_MEAL"))
                .andExpect(jsonPath("$.data.regimens", hasSize(0)))
                // 과도기 필드: 요법이 없으면 비어 있다
                .andExpect(jsonPath("$.data.startDate").value(nullValue()))
                .andExpect(jsonPath("$.data.schedules", hasSize(0)));
    }

    // 잡는 버그: 요법을 등록해도 약 응답의 regimens 에 안 담겨서, 화면에 복용 시간이 안 뜨는 것
    @Test
    void 요법을_등록하면_약_상세의_regimens에_복용_시간과_함께_담긴다() throws Exception {
        Long medicationId = createMedicationAndGetId(myUserId, "타이레놀");

        createRegimen(myUserId, medicationId, regimenJson("2026-11-01", "2026-11-30", "\"20:00\", \"08:00\""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").exists())
                .andExpect(jsonPath("$.data.dosingType").value("SCHEDULED"))
                .andExpect(jsonPath("$.data.startDate").value("2026-11-01"))
                .andExpect(jsonPath("$.data.endDate").value("2026-11-30"))
                // 순서대로 정렬되고, 초 없이 HH:mm 으로 내려온다
                .andExpect(jsonPath("$.data.schedules[*].time", contains("08:00", "20:00")))
                // 복용 체크에 쓸 복용 시간 id 도 함께 내려온다
                .andExpect(jsonPath("$.data.schedules[0].id").value(notNullValue()))
                .andExpect(jsonPath("$.data.schedules[1].id").value(notNullValue()));

        mockMvc.perform(get("/api/medications/" + medicationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(myUserId))
                        .param("date", "2026-11-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ONGOING"))
                .andExpect(jsonPath("$.data.regimens", hasSize(1)))
                .andExpect(jsonPath("$.data.regimens[0].schedules[*].time", contains("08:00", "20:00")))
                // 과도기 필드는 가장 최근 요법에서 꺼낸 값이다
                .andExpect(jsonPath("$.data.startDate").value("2026-11-01"))
                .andExpect(jsonPath("$.data.schedules[*].time", contains("08:00", "20:00")));
    }

    // 잡는 버그: 새 요법이 기존 요법을 덮어써서, 지난달 복용 기록이 매달린 요법이 사라지는 것
    @Test
    void 같은_약에_요법을_더_등록하면_기존_요법은_그대로_남는다() throws Exception {
        Long medicationId = createMedicationWithRegimen(myUserId, "감기약", "2026-11-05", "2026-11-10");

        createRegimen(myUserId, medicationId, regimenJson("2026-12-08", "2026-12-13", "\"09:00\""))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/medications/" + medicationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(myUserId))
                        .param("date", "2026-12-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.regimens", hasSize(2)))
                .andExpect(jsonPath("$.data.regimens[*].startDate", contains("2026-11-05", "2026-12-08")))
                // 12월 요법의 기간이라 복용 중이다
                .andExpect(jsonPath("$.data.status").value("ONGOING"));
    }

    @Test
    void 내_약_목록은_최근_등록순이고_남의_약은_보이지_않는다() throws Exception {
        createMedicationAndGetId(myUserId, "먼저등록");
        createMedicationAndGetId(myUserId, "나중등록");
        createMedicationAndGetId(otherUserId, "남의약");

        mockMvc.perform(get("/api/medications").header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].name").value("나중등록"))
                .andExpect(jsonPath("$.data[1].name").value("먼저등록"));
    }

    // 잡는 버그: 약을 걸러서 내려줘서(예전 /active) 지난 약을 화면에서 아예 볼 수 없는 것.
    // 이제 전부 내려주고 status 로 구분한다 — 요법 없는 약은 NO_REGIMEN 이라 "복용 종료"에 섞이면 안 된다.
    @Test
    void 약_목록은_전부_내려오고_날짜별_복용_상태가_함께_담긴다() throws Exception {
        createMedicationWithRegimen(myUserId, "복용중", "2026-11-01", "2026-11-30");
        createMedicationWithRegimen(myUserId, "끝난약", "2026-10-01", "2026-10-31");
        createMedicationAndGetId(myUserId, "요법없는약");

        mockMvc.perform(get("/api/medications")
                        .header(HttpHeaders.AUTHORIZATION, bearer(myUserId))
                        .param("date", "2026-11-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(3)))
                // 최근 등록순
                .andExpect(jsonPath("$.data[*].name", contains("요법없는약", "끝난약", "복용중")))
                .andExpect(jsonPath("$.data[*].status", contains("NO_REGIMEN", "FINISHED", "ONGOING")));
    }

    // 잡는 버그: date 를 필수로 받아서, 아직 date 를 안 보내는 프론트의 약 목록이 400 으로 깨지는 것
    @Test
    void date_없이_약_목록을_조회하면_상태만_비고_목록은_내려온다() throws Exception {
        createMedicationWithRegimen(myUserId, "복용중", "2026-11-01", "2026-11-30");

        mockMvc.perform(get("/api/medications").header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].status").value(nullValue()))
                .andExpect(jsonPath("$.data[0].schedules[*].time", contains("08:00")));
    }

    // 잡는 버그: 약 이름을 고쳤더니 요법의 복용 기간/시간까지 초기화되는 것
    @Test
    void 약을_수정하면_이름만_바뀌고_요법은_그대로다() throws Exception {
        Long medicationId = createMedicationWithRegimen(myUserId, "타이레놀", "2026-11-01", null);

        mockMvc.perform(put("/api/medications/" + medicationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(myUserId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(medicationJson("이부프로펜")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("이부프로펜"))
                .andExpect(jsonPath("$.data.regimens", hasSize(1)))
                .andExpect(jsonPath("$.data.regimens[0].startDate").value("2026-11-01"))
                .andExpect(jsonPath("$.data.regimens[0].schedules[*].time", contains("08:00")));
    }

    // 약 삭제는 소프트 삭제다. 약 목록에서는 빠지고 지난 약 목록으로 옮겨간다.
    @Test
    void 약을_삭제하면_약_목록에서_빠지고_지난_약_목록에_나온다() throws Exception {
        Long medicationId = createMedicationWithRegimen(myUserId, "타이레놀", "2026-11-01", null);

        mockMvc.perform(delete("/api/medications/" + medicationId).header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(nullValue()));

        mockMvc.perform(get("/api/medications").header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)));
        mockMvc.perform(get("/api/medications/deleted")
                        .header(HttpHeaders.AUTHORIZATION, bearer(myUserId))
                        .param("date", "2026-11-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].name").value("타이레놀"))
                .andExpect(jsonPath("$.data[0].deletedAt").exists())
                .andExpect(jsonPath("$.data[0].doseLogCount").value(0))
                // 치운 약도 날짜 기준으로 복용 상태를 따로 판정한다 (복용 중인데 치운 경우가 있다)
                .andExpect(jsonPath("$.data[0].status").value("ONGOING"));
    }

    // 잡는 버그: 이미 치운 약을 또 치워서 치운 시각이 덮어써지는 것
    @Test
    void 이미_삭제한_약을_다시_삭제하면_404를_응답한다() throws Exception {
        Long medicationId = createMedicationAndGetId(myUserId, "타이레놀");
        mockMvc.perform(delete("/api/medications/" + medicationId).header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/medications/" + medicationId).header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("MEDICATION_NOT_FOUND"));
    }

    // 잡는 버그: 같은 이름으로 또 등록되어 복용 기록이 두 갈래로 갈라지는 것
    @Test
    void 같은_이름의_약을_또_등록하면_409를_응답한다() throws Exception {
        createMedicationAndGetId(myUserId, "타이레놀");

        createMedication(myUserId, medicationJson("타이레놀"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("MEDICATION_ALREADY_EXISTS"))
                .andExpect(jsonPath("$.error.message").value("이미 등록했던 약입니다."));
    }

    // 치운 약도 이름을 센다 — 새로 만들 게 아니라 복구해야 기록이 이어진다
    @Test
    void 치운_약과_같은_이름으로_등록해도_409이고_복구하면_다시_쓸_수_있다() throws Exception {
        Long medicationId = createMedicationWithRegimen(myUserId, "타이레놀", "2026-11-01", null);
        mockMvc.perform(delete("/api/medications/" + medicationId).header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(status().isOk());

        createMedication(myUserId, medicationJson("타이레놀"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("MEDICATION_ALREADY_EXISTS"));

        // 복구하면 같은 id 로 돌아오고, 요법도 그대로 남아 있다
        mockMvc.perform(post("/api/medications/" + medicationId + "/restore")
                        .header(HttpHeaders.AUTHORIZATION, bearer(myUserId))
                        .param("date", "2026-11-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(medicationId))
                .andExpect(jsonPath("$.data.deletedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.status").value("ONGOING"))
                .andExpect(jsonPath("$.data.regimens", hasSize(1)));

        mockMvc.perform(get("/api/medications").header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].name").value("타이레놀"));
        mockMvc.perform(get("/api/medications/deleted").header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    // 잡는 버그: 치우지도 않은 약에 복구가 먹혀서 updatedAt 만 바뀌는 것
    @Test
    void 치우지_않은_약을_복구하면_404를_응답한다() throws Exception {
        Long medicationId = createMedicationAndGetId(myUserId, "타이레놀");

        mockMvc.perform(post("/api/medications/" + medicationId + "/restore")
                        .header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("MEDICATION_NOT_FOUND"));
    }

    // 남의 지난 약은 복구할 수 없고, 남의 지난 약 목록도 보이지 않는다
    @Test
    void 남의_지난_약은_복구할_수_없고_목록에도_보이지_않는다() throws Exception {
        Long othersMedicationId = createMedicationAndGetId(otherUserId, "남의약");
        mockMvc.perform(delete("/api/medications/" + othersMedicationId).header(HttpHeaders.AUTHORIZATION, bearer(otherUserId)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/medications/" + othersMedicationId + "/restore")
                        .header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("MEDICATION_NOT_FOUND"));
        mockMvc.perform(get("/api/medications/deleted").header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    // 잡는 버그: 치운 약에 요법을 더해서, 지난 약인데 복용 일정이 생기는 것
    @Test
    void 치운_약에는_요법을_더할_수_없다() throws Exception {
        Long medicationId = createMedicationAndGetId(myUserId, "타이레놀");
        mockMvc.perform(delete("/api/medications/" + medicationId).header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(status().isOk());

        createRegimen(myUserId, medicationId, regimenJson("2026-12-01", null, "\"08:00\""))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("MEDICATION_NOT_FOUND"));
    }

    @Test
    void 남의_약을_조회하면_404와_실패_봉투를_응답한다() throws Exception {
        Long othersMedicationId = createMedicationAndGetId(otherUserId, "남의약");

        mockMvc.perform(get("/api/medications/" + othersMedicationId).header(HttpHeaders.AUTHORIZATION, bearer(myUserId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.code").value("MEDICATION_NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("약을 찾을 수 없습니다."));
    }

    @Test
    void 이름이_비어있으면_400과_검증_메시지를_응답한다() throws Exception {
        createMedication(myUserId, medicationJson(" "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.message").value("약 이름을 입력해주세요."));
    }


    @Test
    void Access_Token이_없으면_401과_실패_봉투를_응답한다() throws Exception {
        mockMvc.perform(get("/api/medications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }
}
