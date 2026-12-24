package com.kkobak.server.presentation.doselog;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.kkobak.server.application.doselog.DailyDoseResult;
import com.kkobak.server.domain.medication.DosingType;
import com.kkobak.server.domain.medication.MealTiming;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 하루치 복용 현황 한 칸. 예정 시각은 항상 "HH:mm" 문자열로 내려준다 (초 단위 "08:00:00" 이 섞이지 않게).
@Getter
@RequiredArgsConstructor
public class DailyDoseResponse {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final Long regimenId;
    private final Long scheduleId;      // 필요시 복용(PRN)이면 null
    private final String medicationName;
    private final String dosageText;
    private final MealTiming mealTiming;
    private final DosingType dosingType;
    private final String time;          // "HH:mm", PRN 이면 null
    private final Instant takenAt;      // 아직 안 먹었으면 null
    private final Long checkedBy;
    private final Long doseLogId;       // 기록이 아직 없으면 null
    private final boolean medicationRemoved; // 내 약 목록에서 제거한 약의 기록이면 true

    public static DailyDoseResponse from(DailyDoseResult result) {
        String time = null;
        if (result.getTimeOfDay() != null) {
            time = result.getTimeOfDay().format(TIME_FORMAT);
        }
        return new DailyDoseResponse(result.getRegimenId(), result.getScheduleId(), result.getMedicationName(),
                result.getDosageText(), result.getMealTiming(), result.getDosingType(), time,
                result.getTakenAt(), result.getCheckedBy(), result.getDoseLogId(),
                result.isMedicationRemoved());
    }

    public static List<DailyDoseResponse> fromList(List<DailyDoseResult> results) {
        List<DailyDoseResponse> responses = new ArrayList<>();
        for (DailyDoseResult result : results) {
            responses.add(from(result));
        }
        return responses;
    }
}
