package com.kkobak.server.application.medication;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import com.kkobak.server.domain.medication.DosingType;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 복약 요법 등록/수정에 필요한 값 묶음. 약 정보(이름 등)는 받지 않는다 — 이미 정해져 있다.
@Getter
@RequiredArgsConstructor
public class RegimenCommand {

    private final DosingType dosingType;
    private final LocalDate startDate;
    private final LocalDate endDate;
    /** 정해진 시간 복용이면 하나 이상, 필요시 복용(PRN)이면 비어 있어야 한다 */
    private final List<LocalTime> times;
}
