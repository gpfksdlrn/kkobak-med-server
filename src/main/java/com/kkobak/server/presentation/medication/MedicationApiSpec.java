package com.kkobak.server.presentation.medication;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 약 API 명세 (Swagger 문서 전용).
 * 운영 코드(MedicationController)에 문서용 어노테이션이 섞이지 않도록 명세는 이 인터페이스에만 적는다.
 * 주의: 여기서 ApiResponse 는 Swagger 의 응답 명세 어노테이션이고,
 *       우리 봉투 클래스는 이름이 같아서 com.kkobak.server.global.response.ApiResponse 로 전체 경로를 쓴다.
 */
@Tag(name = "약", description = "약 등록/조회/수정/삭제. 복용 시간(schedules)을 함께 다룬다.")
public interface MedicationApiSpec {

    String PATIENT_ID_DESCRIPTION = "가족이 돌보는 환자의 약을 다룰 때 그 환자의 사용자 id. 내 약이면 비워 둔다. "
            + "수락된 가족 연결이 없으면 404 PATIENT_NOT_FOUND";

    String DATE_DESCRIPTION = "복용 상태(복용 중/복용 종료/요법 없음)를 판정할 기준 날짜. "
            + "서버는 '오늘'을 계산하지 않으므로 클라이언트가 보낸다. 비우면 status 가 null 로 내려온다";

    String REGIMEN_REQUEST_EXAMPLE = "{\"dosingType\": \"SCHEDULED\", \"startDate\": \"2026-12-08\", "
            + "\"endDate\": \"2026-12-13\", \"times\": [\"09:00\", \"21:00\"]}";

    String REGIMEN_CREATED_EXAMPLE = "{\"success\": true, \"data\": {\"id\": 7, \"dosingType\": \"SCHEDULED\", "
            + "\"startDate\": \"2026-12-08\", \"endDate\": \"2026-12-13\", "
            + "\"schedules\": [{\"id\": 11, \"time\": \"09:00\"}]}, \"error\": null}";

    String INVALID_TIMES_EXAMPLE = "{\"success\": false, \"data\": null, \"error\": {\"code\": \"INVALID_DOSING_TIMES\", "
            + "\"message\": \"복용 방식에 맞지 않는 복용 시간입니다.\"}}";

    String REQUEST_EXAMPLE = "{\"name\": \"타이레놀\", \"dosageText\": \"1정\", \"mealTiming\": \"AFTER_MEAL\"}";

    String MEDICATION_EXAMPLE = "{\"success\": true, \"data\": {\"id\": 1, \"name\": \"타이레놀\", \"dosageText\": \"1정\", "
            + "\"mealTiming\": \"AFTER_MEAL\", \"startDate\": \"2026-11-01\", \"endDate\": \"2026-11-30\", "
            + "\"schedules\": [{\"id\": 2, \"time\": \"08:00\"}, {\"id\": 1, \"time\": \"20:00\"}], "
            + "\"createdAt\": \"2026-11-01T13:47:42.768Z\", \"updatedAt\": \"2026-11-01T13:47:42.768Z\"}, \"error\": null}";

    String MEDICATION_LIST_EXAMPLE = "{\"success\": true, \"data\": [{\"id\": 1, \"name\": \"타이레놀\", \"dosageText\": \"1정\", "
            + "\"mealTiming\": \"AFTER_MEAL\", \"startDate\": \"2026-11-01\", \"endDate\": null, "
            + "\"schedules\": [{\"id\": 2, \"time\": \"08:00\"}], "
            + "\"createdAt\": \"2026-11-01T13:47:42.768Z\", \"updatedAt\": \"2026-11-01T13:47:42.768Z\"}], \"error\": null}";

    String DELETED_LIST_EXAMPLE = "{\"success\": true, \"data\": [{\"id\": 3, \"name\": \"감기약\", \"dosageText\": \"1정\", "
            + "\"mealTiming\": \"AFTER_MEAL\", \"status\": \"FINISHED\", \"doseLogCount\": 18, "
            + "\"deletedAt\": \"2026-12-20T05:11:03.120Z\", \"regimens\": []}], \"error\": null}";

    String ALREADY_EXISTS_EXAMPLE = "{\"success\": false, \"data\": null, \"error\": {\"code\": \"MEDICATION_ALREADY_EXISTS\", "
            + "\"message\": \"이미 등록했던 약입니다.\"}}";

    String DELETE_EXAMPLE = "{\"success\": true, \"data\": null, \"error\": null}";

    String NOT_FOUND_EXAMPLE = "{\"success\": false, \"data\": null, \"error\": {\"code\": \"MEDICATION_NOT_FOUND\", "
            + "\"message\": \"약을 찾을 수 없습니다.\"}}";
    String INVALID_INPUT_EXAMPLE = "{\"success\": false, \"data\": null, \"error\": {\"code\": \"INVALID_INPUT\", "
            + "\"message\": \"약 이름을 입력해주세요.\"}}";
    String UNAUTHORIZED_EXAMPLE = "{\"success\": false, \"data\": null, \"error\": {\"code\": \"UNAUTHORIZED\", "
            + "\"message\": \"로그인이 필요합니다.\"}}";

    @Operation(summary = "약 목록",
            description = "약 전체를 최근 등록순으로 조회합니다. patientId 를 비우면 내 약, 넣으면 수락된 가족으로서 돌보는 환자의 약입니다.")
    @ApiResponse(responseCode = "200", description = "성공",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = MEDICATION_LIST_EXAMPLE)))
    @ApiResponse(responseCode = "401", description = "Access Token 없음/만료/위조",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = UNAUTHORIZED_EXAMPLE)))
    com.kkobak.server.global.response.ApiResponse<List<MedicationResponse>> getMedications(
            @Parameter(hidden = true) Long userId,
            @Parameter(description = PATIENT_ID_DESCRIPTION, example = "7") Long patientId,
            @Parameter(description = DATE_DESCRIPTION, example = "2026-12-08") LocalDate date);

    @Operation(summary = "약 상세", description = "약 한 건을 조회합니다. 내 약이거나, 수락된 가족으로서 돌보는 환자의 약이면 볼 수 있습니다. 그 밖의 약과 없는 약은 똑같이 404 로 응답합니다.")
    @ApiResponse(responseCode = "200", description = "성공",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = MEDICATION_EXAMPLE)))
    @ApiResponse(responseCode = "404", description = "없는 약 또는 남의 약",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = NOT_FOUND_EXAMPLE)))
    com.kkobak.server.global.response.ApiResponse<MedicationResponse> getMedication(
            @Parameter(hidden = true) Long userId,
            @Parameter(description = "약 id", example = "1") Long medicationId,
            @Parameter(description = DATE_DESCRIPTION, example = "2026-12-08") LocalDate date);

    @Operation(summary = "지난 약 목록",
            description = "목록에서 치운 약을 최근에 치운 순으로 조회합니다. 복구 화면에서 씁니다.\n\n"
                    + "doseLogCount 는 그 약에 남아 있는 복용 기록 개수입니다 — 복구하면 그 기록이 그대로 이어집니다. "
                    + "복용 상태(status)는 치운 약도 날짜 기준으로 따로 판정합니다 (복용 중인데 치운 경우가 있습니다).")
    @ApiResponse(responseCode = "200", description = "성공",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = DELETED_LIST_EXAMPLE)))
    @ApiResponse(responseCode = "401", description = "Access Token 없음/만료/위조",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = UNAUTHORIZED_EXAMPLE)))
    com.kkobak.server.global.response.ApiResponse<List<MedicationResponse>> getDeletedMedications(
            @Parameter(hidden = true) Long userId,
            @Parameter(description = PATIENT_ID_DESCRIPTION, example = "7") Long patientId,
            @Parameter(description = DATE_DESCRIPTION, example = "2026-12-22") LocalDate date);

    @Operation(summary = "약 등록",
            description = "약과 복용 시간을 함께 등록합니다. times 는 \"HH:mm\" 형식이고 1개 이상 필요합니다. "
                    + "mealTiming: BEFORE_MEAL(식전), AFTER_MEAL(식후), EMPTY_STOMACH(공복), NONE(상관없음).",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = REQUEST_EXAMPLE))))
    @ApiResponse(responseCode = "201", description = "등록 성공",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = MEDICATION_EXAMPLE)))
    @ApiResponse(responseCode = "400", description = "입력값 오류: 이름 비어 있음, 형식 오류 등 (INVALID_INPUT)",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = INVALID_INPUT_EXAMPLE)))
    @ApiResponse(responseCode = "409", description = "같은 이름의 약이 이미 있음 (지난 약으로 치워 둔 것 포함). 복구를 권한다",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = ALREADY_EXISTS_EXAMPLE)))
    com.kkobak.server.global.response.ApiResponse<MedicationResponse> createMedication(
            @Parameter(hidden = true) Long userId,
            @Parameter(description = PATIENT_ID_DESCRIPTION, example = "7") Long patientId,
            @Parameter(description = DATE_DESCRIPTION, example = "2026-12-08") LocalDate date,
            MedicationRequest request);

    @Operation(summary = "약 수정",
            description = "약 정보와 복용 시간을 수정합니다. 복용 시간은 바뀐 것만 반영되어, 안 바뀐 시간의 복용 기록은 유지됩니다. "
                    + "빠진 시간의 복용 기록은 함께 삭제됩니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = REQUEST_EXAMPLE))))
    @ApiResponse(responseCode = "200", description = "수정 성공",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = MEDICATION_EXAMPLE)))
    @ApiResponse(responseCode = "400", description = "입력값 오류 (INVALID_INPUT), 종료일 < 시작일 (INVALID_MEDICATION_PERIOD)",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = INVALID_INPUT_EXAMPLE)))
    @ApiResponse(responseCode = "404", description = "없는 약 또는 남의 약",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = NOT_FOUND_EXAMPLE)))
    com.kkobak.server.global.response.ApiResponse<MedicationResponse> updateMedication(
            @Parameter(hidden = true) Long userId,
            @Parameter(description = "약 id", example = "1") Long medicationId,
            @Parameter(description = DATE_DESCRIPTION, example = "2026-12-08") LocalDate date,
            MedicationRequest request);

    @Operation(summary = "약 삭제",
            description = "약을 목록에서 치웁니다. 행을 지우지 않고 '치운 시각'만 남기므로 "
                    + "복용 요법·복용 시간·지난 복용 기록은 모두 그대로 남습니다.\n\n"
                    + "치운 약은 약 목록과 오늘 복용 일정에서 빠지고, 지난 복용 기록에는 계속 보입니다. "
                    + "지난 약 목록에서 복구할 수 있습니다. 이미 치운 약은 없는 약과 똑같이 404 입니다.")
    @ApiResponse(responseCode = "200", description = "삭제 성공",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = DELETE_EXAMPLE)))
    @ApiResponse(responseCode = "404", description = "없는 약 또는 남의 약",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = NOT_FOUND_EXAMPLE)))
    com.kkobak.server.global.response.ApiResponse<Void> deleteMedication(
            @Parameter(hidden = true) Long userId,
            @Parameter(description = "약 id", example = "1") Long medicationId);

    @Operation(summary = "지난 약 복구",
            description = "치운 약을 다시 약 목록으로 되돌립니다. 약 id 가 그대로라 예전 복용 기록이 그대로 이어집니다.\n\n"
                    + "복용 요법은 새로 만들지 않습니다 — 다시 복용을 시작한다면 요법을 따로 등록해야 합니다. "
                    + "치우지 않은 약은 복구 대상이 아니므로 404 입니다.")
    @ApiResponse(responseCode = "200", description = "복구 성공",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = MEDICATION_EXAMPLE)))
    @ApiResponse(responseCode = "404", description = "없는 약, 남의 약, 또는 치우지 않은 약",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = NOT_FOUND_EXAMPLE)))
    com.kkobak.server.global.response.ApiResponse<MedicationResponse> restoreMedication(
            @Parameter(hidden = true) Long userId,
            @Parameter(description = "복구할 약 id", example = "3") Long medicationId,
            @Parameter(description = DATE_DESCRIPTION, example = "2026-12-22") LocalDate date);

    @Operation(summary = "복약 요법 등록",
            description = "이 약에 새 복용 요법을 더합니다. 기존 요법은 그대로 남습니다 — 같은 약을 다시 복용할 때 "
                    + "요법을 추가하면 과거 복용 기록과 섞이지 않습니다.\n\n"
                    + "정해진 시간 복용(SCHEDULED)은 times 가 하나 이상이어야 하고, "
                    + "필요시 복용(AS_NEEDED)은 times 가 비어 있어야 합니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = REGIMEN_REQUEST_EXAMPLE))))
    @ApiResponse(responseCode = "201", description = "등록 성공",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = REGIMEN_CREATED_EXAMPLE)))
    @ApiResponse(responseCode = "400", description = "복용 방식과 복용 시간이 맞지 않거나 종료일이 시작일보다 빠름",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = INVALID_TIMES_EXAMPLE)))
    @ApiResponse(responseCode = "404", description = "없는 약 또는 남의 약",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = NOT_FOUND_EXAMPLE)))
    com.kkobak.server.global.response.ApiResponse<RegimenResponse> createRegimen(
            @Parameter(hidden = true) Long userId,
            @Parameter(description = "요법을 더할 약 id", example = "3") Long medicationId,
            RegimenRequest request);
}
