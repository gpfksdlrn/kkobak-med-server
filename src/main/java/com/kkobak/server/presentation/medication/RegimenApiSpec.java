package com.kkobak.server.presentation.medication;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 복약 요법 API 명세 (Swagger 문서 전용).
 * 운영 코드(RegimenController)에 문서용 어노테이션이 섞이지 않도록 명세는 이 인터페이스에만 적는다.
 */
@Tag(name = "복약 요법", description = "복약 요법 수정 (등록은 약 API 의 POST /api/medications/{medicationId}/regimens)")
public interface RegimenApiSpec {

    String REGIMEN_REQUEST_EXAMPLE = "{\"dosingType\": \"SCHEDULED\", \"startDate\": \"2026-12-08\", "
            + "\"endDate\": \"2026-12-13\", \"times\": [\"09:00\", \"21:00\"]}";

    String REGIMEN_EXAMPLE = "{\"success\": true, \"data\": {\"id\": 7, \"dosingType\": \"SCHEDULED\", "
            + "\"startDate\": \"2026-12-08\", \"endDate\": \"2026-12-13\", "
            + "\"schedules\": [{\"id\": 11, \"time\": \"09:00\"}, {\"id\": 12, \"time\": \"21:00\"}]}, \"error\": null}";

    String REGIMEN_NOT_FOUND_EXAMPLE = "{\"success\": false, \"data\": null, \"error\": {\"code\": \"REGIMEN_NOT_FOUND\", "
            + "\"message\": \"복약 요법을 찾을 수 없습니다.\"}}";

    String INVALID_TIMES_EXAMPLE = "{\"success\": false, \"data\": null, \"error\": {\"code\": \"INVALID_DOSING_TIMES\", "
            + "\"message\": \"복용 방식에 맞지 않는 복용 시간입니다.\"}}";

    @Operation(summary = "복약 요법 수정",
            description = "요법의 복용 기간과 복용 시간을 고칩니다. 약 이름·복용량은 약 API 로 고칩니다.\n\n"
                    + "복용 시간은 통째로 지웠다 다시 만들지 않고 달라진 것만 반영합니다. "
                    + "그래서 안 바뀐 시간의 복용 기록은 사라지지 않습니다.\n\n"
                    + "요법 영구 삭제는 제공하지 않습니다 — 지우면 그 기간의 복용 기록이 함께 사라지기 때문입니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = REGIMEN_REQUEST_EXAMPLE))))
    @ApiResponse(responseCode = "200", description = "수정 성공",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = REGIMEN_EXAMPLE)))
    @ApiResponse(responseCode = "400", description = "복용 방식과 복용 시간이 맞지 않거나 종료일이 시작일보다 빠름",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = INVALID_TIMES_EXAMPLE)))
    @ApiResponse(responseCode = "404", description = "없는 요법 또는 남의 요법",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = REGIMEN_NOT_FOUND_EXAMPLE)))
    com.kkobak.server.global.response.ApiResponse<RegimenResponse> updateRegimen(
            @Parameter(hidden = true) Long userId,
            @Parameter(description = "수정할 요법 id", example = "7") Long regimenId,
            RegimenRequest request);
}
