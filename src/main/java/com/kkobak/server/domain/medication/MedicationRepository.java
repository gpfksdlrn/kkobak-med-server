package com.kkobak.server.domain.medication;

import java.util.List;
import java.util.Optional;

public interface MedicationRepository {

    Medication save(Medication medication);

    Optional<Medication> findById(Long id);

    // 이 주인(userId)의 약 전체, 최근 등록순. 치운 약(지난 약)은 빼고.
    List<Medication> findAllByUserId(Long userId);

    // 이 주인의 지난 약(치운 약) 전체, 최근에 치운 순
    List<Medication> findAllDeletedByUserId(Long userId);

    // 같은 이름의 약이 이미 있는지 본다 (치운 약도 센다). 재등록 시 409 로 알려주려는 것.
    Optional<Medication> findByUserIdAndName(Long userId, String name);

    // 복용 시간(schedule) id 로 그 시간이 속한 약을 찾는다. 복용 시간은 약을 통해서만 다룬다.
    Optional<Medication> findByScheduleId(Long scheduleId);

    // 요법 하나. 약까지 함께 가져와 주인을 확인할 수 있어야 한다.
    Optional<Regimen> findRegimenById(Long regimenId);

    // 복용 시간이 속한 요법. 그 날짜가 복용 기간인지 판단할 때 쓴다 (날짜는 요법이 들고 있다).
    Optional<Regimen> findRegimenByScheduleId(Long scheduleId);

    // 지금까지의 변경을 DB 에 즉시 반영한다. 수정 중 새로 추가된 복용 시간의 id 를 바로 받기 위해 쓴다.
    void flush();
}
