package com.kkobak.server.infrastructure.doselog;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.kkobak.server.domain.doselog.DailyDose;
import com.kkobak.server.domain.doselog.DoseLog;
import com.kkobak.server.domain.doselog.DoseLogRepository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class DoseLogRepositoryAdapter implements DoseLogRepository {

    private final DoseLogJpaRepository doseLogJpaRepository;

    @Override
    public DoseLog save(DoseLog doseLog) {
        return doseLogJpaRepository.save(doseLog);
    }

    @Override
    public DoseLog upsertTaken(Long regimenId, Long scheduleId, LocalDate scheduledDate, Instant takenAt, Long checkedBy) {
        doseLogJpaRepository.upsertTaken(regimenId, scheduleId, scheduledDate, takenAt, checkedBy);
        // 바로 위에서 만들었거나 고친 행이므로 반드시 있다
        return doseLogJpaRepository.findByScheduleIdAndScheduledDate(scheduleId, scheduledDate)
                .orElseThrow(() -> new IllegalStateException("upsert 직후 복용 기록을 찾지 못했습니다."));
    }

    @Override
    public Optional<DoseLog> findByScheduleIdAndScheduledDate(Long scheduleId, LocalDate scheduledDate) {
        return doseLogJpaRepository.findByScheduleIdAndScheduledDate(scheduleId, scheduledDate);
    }

    @Override
    public int deleteByScheduleIdAndScheduledDate(Long scheduleId, LocalDate scheduledDate) {
        return doseLogJpaRepository.deleteByScheduleIdAndScheduledDate(scheduleId, scheduledDate);
    }

    @Override
    public List<DoseLog> findAllByUserIdAndDate(Long userId, LocalDate date) {
        return doseLogJpaRepository.findAllByUserIdAndDate(userId, date);
    }

    @Override
    public Map<Long, Long> countByMedicationIds(List<Long> medicationIds) {
        Map<Long, Long> counts = new HashMap<>();
        if (medicationIds.isEmpty()) {
            // in () 는 SQL 문법 오류다. 빈 목록이면 물어볼 것도 없다.
            return counts;
        }
        for (Object[] row : doseLogJpaRepository.countByMedicationIds(medicationIds)) {
            Long medicationId = (Long) row[0];
            Long count = (Long) row[1];
            counts.put(medicationId, count);
        }
        return counts;
    }

    @Override
    public List<DailyDose> findDailyDoses(Long userId, LocalDate date) {
        List<DailyDose> doses = new ArrayList<>(doseLogJpaRepository.findScheduledDoses(userId, date));

        // 위에서 이미 담은 기록은 doseLogId 로 걸러낸다 (같은 기록이 두 번 나오면 안 된다)
        List<Long> alreadyAdded = new ArrayList<>();
        for (DailyDose dose : doses) {
            if (dose.getDoseLogId() != null) {
                alreadyAdded.add(dose.getDoseLogId());
            }
        }

        for (DailyDose recorded : doseLogJpaRepository.findRecordedDoses(userId, date)) {
            if (!alreadyAdded.contains(recorded.getDoseLogId())) {
                doses.add(recorded);
            }
        }
        return doses;
    }
}
