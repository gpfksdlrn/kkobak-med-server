package com.kkobak.server.presentation.medication;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.kkobak.server.application.medication.MedicationFacade;
import com.kkobak.server.global.response.ApiResponse;
import com.kkobak.server.global.security.LoginUserId;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 복약 요법 API. 요법 등록은 약에 속하므로 /api/medications/{id}/regimens 가 받고,
 * 이미 만들어진 요법을 다루는 것은 여기서 받는다.
 *
 * 요법 영구 삭제는 제공하지 않는다 — 지우면 그 기간의 복용 기록이 CASCADE 로 함께 사라진다.
 * 잘못 만든 요법은 수정으로 고친다.
 */
@RestController
@RequestMapping("/api/regimens")
@RequiredArgsConstructor
public class RegimenController implements RegimenApiSpec {

    private final MedicationFacade medicationFacade;

    @Override
    @PutMapping("/{regimenId}")
    public ApiResponse<RegimenResponse> updateRegimen(@LoginUserId Long userId,
                                                      @PathVariable Long regimenId,
                                                      @Valid @RequestBody RegimenRequest request) {
        return ApiResponse.success(RegimenResponse.from(
                medicationFacade.updateRegimen(userId, regimenId, request.toCommand())));
    }
}
