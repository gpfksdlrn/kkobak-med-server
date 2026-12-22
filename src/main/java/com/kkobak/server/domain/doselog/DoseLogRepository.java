package com.kkobak.server.domain.doselog;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface DoseLogRepository {

    DoseLog save(DoseLog doseLog);

    /**
     * 복용 체크 (upsert): 그날 기록이 없으면 만들고, 있으면 복용 시각과 체크한 사람을 바꾼다. 바뀐 뒤의 기록을 돌려준다.
     * "있나 확인 → 없으면 저장"을 두 번에 나눠 하면 동시에 들어온 요청끼리 부딪히므로, 한 번에 처리해야 한다.
     */
    DoseLog upsertTaken(Long regimenId, Long scheduleId, LocalDate scheduledDate, Instant takenAt, Long checkedBy);

    Optional<DoseLog> findByScheduleIdAndScheduledDate(Long scheduleId, LocalDate scheduledDate);

    /**
     * 복용 체크 취소: 그날 그 복용 시간의 기록을 지운다. 지운 건수를 돌려준다.
     * 기록이 없어도 예외를 내지 않는다 - 두 번 눌러도 "안 먹음"이라는 결과는 같다.
     * taken_at 만 비우지 않고 행을 지우는 이유: checked_by 에 '예전에 체크한 사람'이 남아 거짓이 된다.
     */
    int deleteByScheduleIdAndScheduledDate(Long scheduleId, LocalDate scheduledDate);

    // 이 주인(userId)의 약들의 복용 시간에 대한, 특정 날짜의 복용 기록 전부
    List<DoseLog> findAllByUserIdAndDate(Long userId, LocalDate date);

    /**
     * 그 날짜의 복용 현황 (조회 전용). 약 이름까지 붙여서 한 번에 돌려준다.
     * 두 곳에서 모은다: 그 날짜에 복용 기간인 요법의 복용 시간들, 그리고 그 날짜의 복용 기록들.
     * 뒤쪽이 필요한 이유는 요법 날짜가 바뀌어 더 이상 활성이 아닌 기록(고아)과
     * 복용 시간이 없는 필요시 복용(PRN)이 앞쪽에 안 잡히기 때문이다.
     */
    List<DailyDose> findDailyDoses(Long userId, LocalDate date);

    /**
     * 약 id 별 복용 기록 개수. 지난 약 목록에서 "복용 기록 N건"을 보여줘, 복구할지 판단하게 한다.
     * 기록이 하나도 없는 약은 결과에 들어 있지 않다 (0 은 돌려주지 않는다).
     */
    Map<Long, Long> countByMedicationIds(List<Long> medicationIds);
}
