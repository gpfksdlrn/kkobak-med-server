package com.kkobak.server.application.doselog;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.kkobak.server.domain.care.AccessScope;
import com.kkobak.server.domain.doselog.DailyDose;
import com.kkobak.server.domain.doselog.DoseLog;
import com.kkobak.server.domain.doselog.DoseLogRepository;
import com.kkobak.server.global.exception.BusinessException;
import com.kkobak.server.global.exception.ErrorCode;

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

    /**
     * 복용 기록 한 건만 지운다. 기록 화면에서 잘못 남은 기록을 고치는 길이다.
     * 없는 기록과 남의 기록을 똑같이 "없음"으로 응답한다 (남의 기록이 있다는 사실 자체를 숨김).
     */
    public void deleteDoseLog(AccessScope scope, Long doseLogId) {
        Optional<Long> foundOwnerId = doseLogRepository.findOwnerIdById(doseLogId);
        if (!foundOwnerId.isPresent() || !scope.canAccess(foundOwnerId.get())) {
            throw new BusinessException(ErrorCode.DOSE_LOG_NOT_FOUND);
        }
        doseLogRepository.deleteById(doseLogId);
    }

    // 그 날짜의 복용 현황. 약 이름까지 붙어 있어서 화면이 따로 약 목록을 받아 짝지을 필요가 없다.
    public List<DailyDose> getDailyDoses(Long ownerId, LocalDate date) {
        return doseLogRepository.findDailyDoses(ownerId, date);
    }
}
