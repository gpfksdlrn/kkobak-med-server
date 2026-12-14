package com.kkobak.server.application.doselog;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;

import com.kkobak.server.domain.doselog.DailyDose;
import com.kkobak.server.domain.doselog.DoseLog;
import com.kkobak.server.domain.doselog.DoseLogRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DoseLogService {

    private final DoseLogRepository doseLogRepository;
    private final Clock clock;

    /**
     * 복용 체크. 그날 기록이 없으면 만들고, 있으면 복용 시각만 갱신한다 (upsert).
     * 같은 요청을 여러 번, 동시에 보내도 기록은 하나만 남고 모두 성공한다.
     */
    // checkedBy: 체크한 사람 (본인 또는 가족)
    public DoseLog check(Long regimenId, Long scheduleId, LocalDate scheduledDate, Long checkedBy) {
        Instant now = clock.instant();
        return doseLogRepository.upsertTaken(regimenId, scheduleId, scheduledDate, now, checkedBy);
    }

    // 복용 체크 취소. 잘못 눌렀을 때 되돌리는 길이다 (없으면 실수를 고칠 수 없다).
    public void uncheck(Long scheduleId, LocalDate scheduledDate) {
        doseLogRepository.deleteByScheduleIdAndScheduledDate(scheduleId, scheduledDate);
    }

    // ownerId: 약 주인 (본인 또는 돌보는 환자)
    public List<DoseLog> getDoseLogs(Long ownerId, LocalDate date) {
        return doseLogRepository.findAllByUserIdAndDate(ownerId, date);
    }

    // 그 날짜의 복용 현황. 약 이름까지 붙어 있어서 화면이 따로 약 목록을 받아 짝지을 필요가 없다.
    public List<DailyDose> getDailyDoses(Long ownerId, LocalDate date) {
        return doseLogRepository.findDailyDoses(ownerId, date);
    }
}
