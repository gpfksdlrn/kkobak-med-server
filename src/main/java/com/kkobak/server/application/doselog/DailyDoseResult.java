package com.kkobak.server.application.doselog;

import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import com.kkobak.server.domain.doselog.DailyDose;
import com.kkobak.server.domain.medication.DosingType;
import com.kkobak.server.domain.medication.MealTiming;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// Facade 가 돌려주는 결과. Entity 와 조회 모델을 트랜잭션 밖으로 내보내지 않으려고 값만 복사해 담는다.
@Getter
@RequiredArgsConstructor
public class DailyDoseResult {

    private final Long regimenId;
    private final Long scheduleId;
    private final String medicationName;
    private final String dosageText;
    private final MealTiming mealTiming;
    private final DosingType dosingType;
    private final LocalTime timeOfDay;
    private final Instant takenAt;
    private final Long checkedBy;
    private final Long doseLogId;
    /** 그 약을 내 약 목록에서 제거했는가. 제거한 약은 오늘 할 일에 뜨면 안 된다. */
    private final boolean medicationRemoved;

    public static DailyDoseResult from(DailyDose dose) {
        return new DailyDoseResult(dose.getRegimenId(), dose.getScheduleId(), dose.getMedicationName(),
                dose.getDosageText(), dose.getMealTiming(), dose.getDosingType(), dose.getTimeOfDay(),
                dose.getTakenAt(), dose.getCheckedBy(), dose.getDoseLogId(), dose.isMedicationRemoved());
    }

    public static List<DailyDoseResult> fromList(List<DailyDose> doses) {
        List<DailyDoseResult> results = new ArrayList<>();
        for (DailyDose dose : doses) {
            results.add(from(dose));
        }
        return results;
    }
}
