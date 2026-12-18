package com.kkobak.server.presentation.medication;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.kkobak.server.application.medication.RegimenResult;
import com.kkobak.server.domain.medication.DosingType;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 복약 요법 응답. 복용 시간은 항상 "HH:mm" 문자열로 내려준다 (초 단위 "08:00:00" 이 섞이지 않게).
@Getter
@RequiredArgsConstructor
public class RegimenResponse {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final Long id;
    private final DosingType dosingType;
    private final LocalDate startDate;
    private final LocalDate endDate;
    private final List<ScheduleResponse> schedules;

    public static RegimenResponse from(RegimenResult result) {
        return new RegimenResponse(result.getId(), result.getDosingType(),
                result.getStartDate(), result.getEndDate(), schedulesOf(result));
    }

    public static List<RegimenResponse> fromList(List<RegimenResult> results) {
        List<RegimenResponse> responses = new ArrayList<>();
        for (RegimenResult result : results) {
            responses.add(from(result));
        }
        return responses;
    }

    // 과도기 응답(MedicationResponse.schedules)에서도 같은 변환을 쓴다
    public static List<ScheduleResponse> schedulesOf(RegimenResult result) {
        List<ScheduleResponse> schedules = new ArrayList<>();
        for (RegimenResult.ScheduleResult schedule : result.getSchedules()) {
            schedules.add(new ScheduleResponse(schedule.getId(), schedule.getTimeOfDay().format(TIME_FORMAT)));
        }
        return schedules;
    }

    // 복용 시간 하나. 복용 체크(PUT /api/dose-logs)에 이 id 를 쓴다.
    @Getter
    @RequiredArgsConstructor
    public static class ScheduleResponse {

        private final Long id;
        private final String time;
    }
}
