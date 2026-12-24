package com.kkobak.server.infrastructure.doselog;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.kkobak.server.domain.doselog.DailyDose;
import com.kkobak.server.domain.doselog.DoseLog;

interface DoseLogJpaRepository extends JpaRepository<DoseLog, Long> {

    Optional<DoseLog> findByScheduleIdAndScheduledDate(Long scheduleId, LocalDate scheduledDate);

    // 복용 기록 -> 요법 -> 약 -> 주인(user) 순으로 거슬러 올라가 그 주인(userId)의 것만 고른다.
    // regimen_id 로 보는 이유: 필요시 복용(PRN)은 schedule_id 가 비어 있어서 복용 시간으로는 못 찾는다.
    @Query("select d from DoseLog d where d.scheduledDate = :date and d.regimenId in "
            + "(select r.id from Regimen r where r.medication.userId = :userId) order by d.id asc")
    List<DoseLog> findAllByUserIdAndDate(@Param("userId") Long userId, @Param("date") LocalDate date);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    int deleteByScheduleIdAndScheduledDate(Long scheduleId, LocalDate scheduledDate);

    // (1) 그 날짜에 복용 기간인 요법의 복용 시간들. 기록이 아직 없어도 나와야 하므로 left join 이다.
    @Query("select new com.kkobak.server.domain.doselog.DailyDose("
            + "r.id, s.id, m.name, m.dosageText, m.mealTiming, r.dosingType, s.timeOfDay, "
            + "d.takenAt, d.checkedBy, d.id, m.deletedAt) "
            + "from Schedule s join s.regimen r join r.medication m "
            + "left join DoseLog d on d.scheduleId = s.id and d.scheduledDate = :date "
            + "where m.userId = :userId and m.deletedAt is null and r.startDate <= :date "
            + "and (r.endDate is null or r.endDate >= :date) "
            + "order by s.timeOfDay asc, s.id asc")
    List<DailyDose> findScheduledDoses(@Param("userId") Long userId, @Param("date") LocalDate date);

    // (2) 그 날짜의 복용 기록 전부. (1)에 안 잡힌 것을 건지려고 기록 쪽에서도 훑는다 —
    //     요법 날짜가 바뀌어 활성이 아니게 된 기록(고아)과, 복용 시간이 없는 필요시 복용(PRN).
    //     여기에는 일부러 deletedAt 필터를 걸지 않는다: 치운 약의 지난 복용 기록은 남아야 한다.
    //     "오늘 할 일에서는 빼고 과거 기록에는 남긴다" 가 (1)과 (2)의 필터 차이로 이루어진다.
    @Query("select new com.kkobak.server.domain.doselog.DailyDose("
            + "r.id, d.scheduleId, m.name, m.dosageText, m.mealTiming, r.dosingType, s.timeOfDay, "
            + "d.takenAt, d.checkedBy, d.id, m.deletedAt) "
            + "from DoseLog d join Regimen r on r.id = d.regimenId join r.medication m "
            + "left join Schedule s on s.id = d.scheduleId "
            + "where m.userId = :userId and d.scheduledDate = :date "
            + "order by s.timeOfDay asc, d.id asc")
    List<DailyDose> findRecordedDoses(@Param("userId") Long userId, @Param("date") LocalDate date);

    // 약 id 별 복용 기록 개수. 복용 기록은 요법에 매달려 있으므로 요법을 거쳐 약으로 묶는다.
    @Query("select r.medication.id, count(d.id) from DoseLog d join Regimen r on r.id = d.regimenId "
            + "where r.medication.id in :medicationIds group by r.medication.id")
    List<Object[]> countByMedicationIds(@Param("medicationIds") List<Long> medicationIds);

    // PostgreSQL 의 upsert. (schedule_id, scheduled_date) 가 이미 있으면 INSERT 대신 taken_at, checked_by 만 UPDATE 한다.
    // DB 가 한 문장 안에서 판단하므로 동시에 여러 요청이 와도 충돌(UNIQUE 위반)이 나지 않는다.
    // clearAutomatically: JPA 를 거치지 않고 DB 를 바꿨으니, 메모리에 남은 옛 값(캐시)을 비운다.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "INSERT INTO dose_logs (regimen_id, schedule_id, scheduled_date, taken_at, checked_by, created_at) "
            + "VALUES (:regimenId, :scheduleId, :scheduledDate, :takenAt, :checkedBy, :takenAt) "
            + "ON CONFLICT (schedule_id, scheduled_date) "
            + "DO UPDATE SET taken_at = EXCLUDED.taken_at, checked_by = EXCLUDED.checked_by")
    int upsertTaken(@Param("regimenId") Long regimenId, @Param("scheduleId") Long scheduleId,
                    @Param("scheduledDate") LocalDate scheduledDate,
                    @Param("takenAt") Instant takenAt, @Param("checkedBy") Long checkedBy);
}
