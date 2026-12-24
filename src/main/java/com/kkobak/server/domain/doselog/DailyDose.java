package com.kkobak.server.domain.doselog;

import java.time.Instant;
import java.time.LocalTime;

import com.kkobak.server.domain.medication.DosingType;
import com.kkobak.server.domain.medication.MealTiming;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 어느 하루의 복용 한 칸 (조회 전용). 약 · 복약 요법 · 복용 시간 · 복용 기록을 가로질러 모은 값이라
 * 어느 한 Entity 에도 속하지 않는다. 저장하지 않고 읽기만 한다.
 *
 * 복용 상태(예정/완료/놓침)는 여기 담지 않는다. 그건 "지금 몇 시인가"에 따라 달라져서
 * 클라이언트가 계산한다 (서버는 '오늘'을 모른다).
 */
@Getter
@RequiredArgsConstructor
public class DailyDose {

    private final Long regimenId;
    /** 정해진 시간 복용이면 그 복용 시간 id. 필요시 복용(PRN)이면 비어 있다. */
    private final Long scheduleId;
    private final String medicationName;
    private final String dosageText;
    private final MealTiming mealTiming;
    private final DosingType dosingType;
    /** 예정 시각. PRN 이면 비어 있다. */
    private final LocalTime timeOfDay;
    /** 복용한 시각. 아직 안 먹었으면 비어 있다. */
    private final Instant takenAt;
    private final Long checkedBy;
    /** 복용 기록 id. 기록이 아직 없으면 비어 있다. */
    private final Long doseLogId;
    /**
     * 그 약을 내 약 목록에서 제거한 시각. 안 제거했으면 비어 있다.
     *
     * 제거한 약의 지난 복용 기록은 남지만 오늘 할 일에는 뜨면 안 된다. 그 둘을 한 응답으로
     * 내보내므로, 어느 칸이 제거한 약의 것인지 클라이언트가 가릴 수 있어야 한다.
     */
    private final Instant medicationDeletedAt;

    public boolean isTaken() {
        return takenAt != null;
    }

    public boolean isMedicationRemoved() {
        return medicationDeletedAt != null;
    }
}
