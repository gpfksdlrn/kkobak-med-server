package com.kkobak.server.presentation.medication;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import com.kkobak.server.application.medication.RegimenCommand;
import com.kkobak.server.domain.medication.DosingType;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 복약 요법 등록/수정 요청 본문 (JSON). 약 정보는 받지 않는다 — 이미 정해져 있다.
 * 복용 방식과 복용 시간이 맞는지(SCHEDULED 면 시간 필수, AS_NEEDED 면 비어 있어야 함)는
 * 업무 규칙이라 도메인(Regimen.validateTimes)에서 본다.
 */
@Getter
@Setter
@NoArgsConstructor
public class RegimenRequest {

    @NotNull(message = "복용 방식을 선택해주세요.")
    private DosingType dosingType;

    @NotNull(message = "복용 시작일을 선택해주세요.")
    private LocalDate startDate;

    private LocalDate endDate;

    /** 정해진 시간 복용이면 하나 이상. 필요시 복용(PRN)이면 비우거나 넣지 않는다 */
    private List<@NotNull(message = "복용 시간을 입력해주세요.") LocalTime> times;

    public RegimenCommand toCommand() {
        List<LocalTime> safeTimes = times;
        if (safeTimes == null) {
            safeTimes = new ArrayList<>();
        }
        return new RegimenCommand(dosingType, startDate, endDate, safeTimes);
    }
}
