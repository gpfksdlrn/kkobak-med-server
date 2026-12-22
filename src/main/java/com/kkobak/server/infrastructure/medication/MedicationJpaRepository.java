package com.kkobak.server.infrastructure.medication;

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
            + "where m.userId = :userId and m.deletedAt is null "
            + "order by m.createdAt desc, m.id desc")
    List<Medication> findAllWithRegimensByUserId(@Param("userId") Long userId);

    // 지난 약(목록에서 치운 약) 목록. 위 조회와 조건이 정확히 반대다.
    @Query("select distinct m from Medication m "
            + "left join fetch m.regimens "
            + "where m.userId = :userId and m.deletedAt is not null "
            + "order by m.deletedAt desc, m.id desc")
    List<Medication> findAllDeletedWithRegimensByUserId(@Param("userId") Long userId);

    // 같은 이름의 약이 이미 있는지 본다. 치운 약도 센다 — 지난 약으로 남아 있는데 또 등록하면
    // 기록이 두 갈래로 갈라지므로, 등록을 막고 복구를 권한다.
    @Query("select m from Medication m where m.userId = :userId and m.name = :name "
            + "order by m.id asc limit 1")
    Optional<Medication> findByUserIdAndName(@Param("userId") Long userId, @Param("name") String name);

    // 복용 시간 -> 요법 -> 약 순으로 거슬러 올라간다.
    // 치운 약은 복용 체크/취소를 할 수 없어야 하므로 여기서 거른다.
    @Query("select m from Medication m join m.regimens r join r.schedules s "
            + "where s.id = :scheduleId and m.deletedAt is null")
    Optional<Medication> findByScheduleId(@Param("scheduleId") Long scheduleId);

    // 요법 하나 + 약 (주인 확인용). fetch 로 가져와야 트랜잭션 밖에서 안 터진다
    @Query("select r from Regimen r join fetch r.medication m "
            + "where r.id = :regimenId and m.deletedAt is null")
    Optional<Regimen> findRegimenById(@Param("regimenId") Long regimenId);

    // 복용 시간이 속한 요법. 그 날짜가 복용 기간인지 보려면 약이 아니라 요법이 필요하다.
    @Query("select r from Regimen r join r.schedules s "
            + "where s.id = :scheduleId and r.medication.deletedAt is null")
    Optional<Regimen> findRegimenByScheduleId(@Param("scheduleId") Long scheduleId);
}
