package com.kkobak.server.application.medication;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.kkobak.server.domain.care.AccessScope;
import com.kkobak.server.domain.medication.DosingType;
import com.kkobak.server.domain.medication.Medication;
import com.kkobak.server.domain.medication.MedicationRepository;
import com.kkobak.server.domain.medication.Regimen;
import com.kkobak.server.global.exception.BusinessException;
import com.kkobak.server.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

/**
 * 약 도메인의 업무 로직. 트랜잭션은 이 Service 를 부르는 Facade 가 연다.
 * 권한: AccessScope(본인 + 수락된 가족으로서 돌보는 환자)에 들어가는 사람의 약만 다룰 수 있다.
 * 다룰 수 없는 약은 없는 약과 똑같이 응답한다 (남의 약이 존재한다는 사실 자체가 새지 않게).
 */
@Service
@RequiredArgsConstructor
public class MedicationService {

    private final MedicationRepository medicationRepository;
    private final Clock clock;

    // patientId 가 없으면 내 약, 있으면 돌보는 환자의 약으로 등록한다
    public Medication create(AccessScope scope, Long patientId, MedicationCommand command) {
        Long ownerId = scope.resolveTargetUserId(patientId);
        // 같은 이름의 약이 이미 있으면(치운 약 포함) 막는다. 두 번 등록하면 복용 기록이 두 갈래로 갈라진다.
        // 치운 약이면 새로 만들 게 아니라 복구해야 하므로, 합칠지 말지는 사용자가 정하게 한다.
        if (medicationRepository.findByUserIdAndName(ownerId, command.getName()).isPresent()) {
            throw new BusinessException(ErrorCode.MEDICATION_ALREADY_EXISTS);
        }
        Instant now = clock.instant();
        // 약은 정체만 갖고 생긴다. 복용 기간과 시간은 요법으로 따로 등록한다 (요법 0개인 약이 허용된다)
        Medication medication = new Medication(ownerId, command.getName(), command.getDosageText(),
                command.getMealTiming(), now);
        return medicationRepository.save(medication);
    }

    public Medication getAccessibleMedication(AccessScope scope, Long medicationId) {
        Optional<Medication> foundMedication = medicationRepository.findById(medicationId);
        if (!foundMedication.isPresent() || !scope.canAccess(foundMedication.get().getUserId())) {
            throw new BusinessException(ErrorCode.MEDICATION_NOT_FOUND);
        }
        return foundMedication.get();
    }

    // 복용 시간 id 로 약을 찾는다. 없거나 다룰 수 없으면 똑같이 "복용 시간을 찾을 수 없음".
    public Medication getAccessibleMedicationByScheduleId(AccessScope scope, Long scheduleId) {
        Optional<Medication> foundMedication = medicationRepository.findByScheduleId(scheduleId);
        if (!foundMedication.isPresent() || !scope.canAccess(foundMedication.get().getUserId())) {
            throw new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND);
        }
        return foundMedication.get();
    }

    /**
     * 복용 체크용: 다룰 수 있는 약이면서, 그 날짜가 그 요법의 복용 기간이어야 한다.
     * 권한 확인을 먼저 한다. 남의 약인데 "기간이 아님"(400)이 먼저 나가면 남의 약의 복용 기간이 새기 때문.
     * 복용 기록은 요법에도 매달리므로(dose_logs.regimen_id) 요법을 돌려준다.
     */
    public Regimen getAccessibleActiveRegimenByScheduleId(AccessScope scope, Long scheduleId, LocalDate date) {
        getAccessibleMedicationByScheduleId(scope, scheduleId);
        Optional<Regimen> foundRegimen = medicationRepository.findRegimenByScheduleId(scheduleId);
        if (!foundRegimen.isPresent()) {
            throw new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND);
        }
        if (!foundRegimen.get().isActiveOn(date)) {
            throw new BusinessException(ErrorCode.DOSE_DATE_OUT_OF_PERIOD);
        }
        return foundRegimen.get();
    }

    public List<Medication> getMedications(AccessScope scope, Long patientId) {
        return medicationRepository.findAllByUserId(scope.resolveTargetUserId(patientId));
    }

    // 지난 약(목록에서 치운 약). 복구 화면에서 쓴다.
    public List<Medication> getDeletedMedications(AccessScope scope, Long patientId) {
        return medicationRepository.findAllDeletedByUserId(scope.resolveTargetUserId(patientId));
    }

    // 변경 내용은 트랜잭션이 끝날 때 JPA 가 알아서 UPDATE 한다 (변경 감지). 그래서 save 를 다시 부르지 않는다.
    public Medication update(AccessScope scope, Long medicationId, MedicationCommand command) {
        Medication medication = getAccessibleMedication(scope, medicationId);
        medication.update(command.getName(), command.getDosageText(), command.getMealTiming(), clock.instant());
        return medication;
    }

    /**
     * 약을 목록에서 치운다. 행을 지우지 않고 deleted_at 만 남긴다 —
     * 지우면 FK CASCADE 로 요법·복용 시간·복용 기록까지 함께 사라지기 때문이다.
     * 이미 치운 약은 없는 약과 똑같이 응답한다 (목록에 없으니 사용자에게는 없는 약이다).
     */
    public Medication delete(AccessScope scope, Long medicationId) {
        Medication medication = getAccessibleMedication(scope, medicationId);
        if (medication.isDeleted()) {
            throw new BusinessException(ErrorCode.MEDICATION_NOT_FOUND);
        }
        medication.softDelete(clock.instant());
        return medication;
    }

    // 지난 약을 되살린다. id 가 그대로라 예전 복용 기록이 그대로 이어진다. 요법은 만들지 않는다.
    public Medication restore(AccessScope scope, Long medicationId) {
        Medication medication = getAccessibleMedication(scope, medicationId);
        // 치우지 않은 약은 지난 약 목록에 없다 -> 복구 대상이 아니다
        if (!medication.isDeleted()) {
            throw new BusinessException(ErrorCode.MEDICATION_NOT_FOUND);
        }
        medication.restore(clock.instant());
        return medication;
    }
}
