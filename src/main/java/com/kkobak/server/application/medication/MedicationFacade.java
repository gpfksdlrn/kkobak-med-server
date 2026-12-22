package com.kkobak.server.application.medication;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.kkobak.server.application.care.CareRelationService;
import com.kkobak.server.domain.care.AccessScope;
import com.kkobak.server.domain.doselog.DoseLogRepository;
import com.kkobak.server.domain.medication.Medication;

import lombok.RequiredArgsConstructor;

/**
 * 약 관련 유스케이스의 입구. Controller 는 Facade 만 부른다.
 * - 트랜잭션 경계: 메서드 하나 = 트랜잭션 하나
 * - 권한: 가족 연결(CareRelationService)에서 "이 사람이 다룰 수 있는 범위(AccessScope)"를 받아 약 Service 에 넘긴다
 * - 결과 변환: Entity 를 트랜잭션 안에서 MedicationResult 로 바꿔서 내보낸다
 * patientId: 가족이 돌보는 환자의 약을 다룰 때만 넣는다. 없으면 내 약.
 */
@Component
@RequiredArgsConstructor
public class MedicationFacade {

    private final MedicationService medicationService;
    private final RegimenService regimenService;
    private final CareRelationService careRelationService;
    private final DoseLogRepository doseLogRepository;

    @Transactional
    public MedicationResult createMedication(Long actorId, Long patientId, LocalDate date,
                                             MedicationCommand command) {
        AccessScope scope = careRelationService.getAccessScope(actorId);
        return MedicationResult.from(medicationService.create(scope, patientId, command), date);
    }

    @Transactional(readOnly = true)
    public MedicationResult getMedication(Long actorId, Long medicationId, LocalDate date) {
        AccessScope scope = careRelationService.getAccessScope(actorId);
        return MedicationResult.from(medicationService.getAccessibleMedication(scope, medicationId), date);
    }

    @Transactional(readOnly = true)
    public List<MedicationResult> getMedications(Long actorId, Long patientId, LocalDate date) {
        AccessScope scope = careRelationService.getAccessScope(actorId);
        return MedicationResult.fromList(medicationService.getMedications(scope, patientId), date);
    }

    /**
     * 지난 약(목록에서 치운 약) 목록. 복용 기록 개수를 함께 붙인다 —
     * 복용 기록이 있는 약을 복구하면 그 기록이 그대로 이어지므로, 복구할지 판단할 근거가 된다.
     * 약 도메인과 복용 기록 도메인이 엮이므로 여기(Facade)에서 합친다.
     */
    @Transactional(readOnly = true)
    public List<MedicationResult> getDeletedMedications(Long actorId, Long patientId, LocalDate date) {
        AccessScope scope = careRelationService.getAccessScope(actorId);
        List<Medication> medications = medicationService.getDeletedMedications(scope, patientId);

        List<Long> medicationIds = new ArrayList<>();
        for (Medication medication : medications) {
            medicationIds.add(medication.getId());
        }
        Map<Long, Long> doseLogCounts = doseLogRepository.countByMedicationIds(medicationIds);

        List<MedicationResult> results = new ArrayList<>();
        for (Medication medication : medications) {
            Long count = doseLogCounts.get(medication.getId());
            if (count == null) {
                count = 0L;
            }
            results.add(MedicationResult.from(medication, date, count));
        }
        return results;
    }

    @Transactional
    public MedicationResult updateMedication(Long actorId, Long medicationId, LocalDate date,
                                             MedicationCommand command) {
        AccessScope scope = careRelationService.getAccessScope(actorId);
        return MedicationResult.from(medicationService.update(scope, medicationId, command), date);
    }

    // 약에 새 복용 요법을 더한다. 기존 요법은 그대로 둔다.
    @Transactional
    public RegimenResult createRegimen(Long actorId, Long medicationId, RegimenCommand command) {
        AccessScope scope = careRelationService.getAccessScope(actorId);
        Medication medication = medicationService.getAccessibleMedication(scope, medicationId);
        return RegimenResult.from(regimenService.create(medication, command));
    }

    @Transactional
    public RegimenResult updateRegimen(Long actorId, Long regimenId, RegimenCommand command) {
        AccessScope scope = careRelationService.getAccessScope(actorId);
        return RegimenResult.from(regimenService.update(scope, regimenId, command));
    }

    // 목록에서 치운다 (소프트 삭제). 복용 기록은 남는다.
    @Transactional
    public void deleteMedication(Long actorId, Long medicationId) {
        AccessScope scope = careRelationService.getAccessScope(actorId);
        medicationService.delete(scope, medicationId);
    }

    // 지난 약을 되살린다
    @Transactional
    public MedicationResult restoreMedication(Long actorId, Long medicationId, LocalDate date) {
        AccessScope scope = careRelationService.getAccessScope(actorId);
        return MedicationResult.from(medicationService.restore(scope, medicationId), date);
    }
}
