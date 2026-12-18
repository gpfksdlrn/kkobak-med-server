package com.kkobak.server.application.medication;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import com.kkobak.server.domain.medication.DosingType;
import com.kkobak.server.domain.medication.Regimen;
import com.kkobak.server.domain.medication.Schedule;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 복약 요법 하나. Entity 를 트랜잭션 밖으로 내보내지 않으려고 값만 복사해 담는다.
@Getter
@RequiredArgsConstructor
public class RegimenResult {

    private final Long id;
    private final DosingType dosingType;
    private final LocalDate startDate;
    private final LocalDate endDate;
    private final List<ScheduleResult> schedules;

    public static RegimenResult from(Regimen regimen) {
        List<ScheduleResult> schedules = new ArrayList<>();
        for (Schedule schedule : regimen.getSchedules()) {
            schedules.add(new ScheduleResult(schedule.getId(), schedule.getTimeOfDay()));
        }
        return new RegimenResult(regimen.getId(), regimen.getDosingType(),
                regimen.getStartDate(), regimen.getEndDate(), schedules);
    }

    public static List<RegimenResult> fromList(List<Regimen> regimens) {
        List<RegimenResult> results = new ArrayList<>();
        for (Regimen regimen : regimens) {
            results.add(from(regimen));
        }
        return results;
    }

    // 복용 시간 하나. 복용 체크(PUT /api/dose-logs)에 이 id 를 쓴다.
    @Getter
    @RequiredArgsConstructor
    public static class ScheduleResult {

        private final Long id;
        private final LocalTime timeOfDay;
    }
}
