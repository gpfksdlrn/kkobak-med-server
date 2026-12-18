package com.kkobak.server.infrastructure.medication;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.kkobak.server.domain.medication.Medication;
import com.kkobak.server.domain.medication.Regimen;

interface MedicationJpaRepository extends JpaRepository<Medication, Long> {

    // 요법까지만 join fetch 한다. 복용 시간도 같이 fetch 하면 List(bag) 두 개를 동시에 가져오는 셈이라
    // Hibernate 가 MultipleBagFetchException 을 던진다. 복용 시간은 Regimen.schedules 의 @BatchSize 로 한 번에 읽는다.
    @Query("select distinct m from Medication m "
            + "left join fetch m.regimens "
            + "where m.userId = :userId order by m.createdAt desc, m.id desc")
    List<Medication> findAllWithRegimensByUserId(@Param("userId") Long userId);

    // 그 날짜에 복용 기간인 요법을 가진 약. 날짜가 요법에 있으므로 요법을 거쳐 판단한다.
    @Query("select distinct m from Medication m "
            + "join fetch m.regimens r "
            + "where m.userId = :userId and r.startDate <= :date "
            + "and (r.endDate is null or r.endDate >= :date) "
            + "order by m.createdAt desc, m.id desc")
    List<Medication> findActive(@Param("userId") Long userId, @Param("date") LocalDate date);

    // 복용 시간 -> 요법 -> 약 순으로 거슬러 올라간다
    @Query("select m from Medication m join m.regimens r join r.schedules s where s.id = :scheduleId")
    Optional<Medication> findByScheduleId(@Param("scheduleId") Long scheduleId);

    // 요법 하나 + 약 (주인 확인용). fetch 로 가져와야 트랜잭션 밖에서 안 터진다
    @Query("select r from Regimen r join fetch r.medication where r.id = :regimenId")
    Optional<Regimen> findRegimenById(@Param("regimenId") Long regimenId);

    // 복용 시간이 속한 요법. 그 날짜가 복용 기간인지 보려면 약이 아니라 요법이 필요하다.
    @Query("select r from Regimen r join r.schedules s where s.id = :scheduleId")
    Optional<Regimen> findRegimenByScheduleId(@Param("scheduleId") Long scheduleId);
}
