package com.kkobak.server.application.medication;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.kkobak.server.domain.care.AccessScope;
import com.kkobak.server.domain.medication.Medication;
import com.kkobak.server.domain.medication.MedicationRepository;
import com.kkobak.server.domain.medication.Regimen;
import com.kkobak.server.global.exception.BusinessException;
import com.kkobak.server.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

/**
 * 복약 요법의 업무 로직. 트랜잭션은 이 Service 를 부르는 Facade 가 연다.
 * 권한은 약과 같은 길을 쓴다 — 요법은 약에 속하므로 약 주인이 요법 주인이다.
 * 다룰 수 없는 요법은 없는 요법과 똑같이 응답한다.
 */
@Service
@RequiredArgsConstructor
public class RegimenService {

    private final MedicationRepository medicationRepository;
    private final Clock clock;

    // 약에 새 요법을 더한다. 기존 요법은 그대로 둔다 (덮어쓰지 않는다).
    public Regimen create(Medication medication, RegimenCommand command) {
        // 치운 약에는 요법을 더할 수 없다. 다시 먹기 시작한다면 먼저 복구해야 한다.
        if (medication.isDeleted()) {
            throw new BusinessException(ErrorCode.MEDICATION_NOT_FOUND);
        }
        Regimen.validateTimes(command.getDosingType(), command.getTimes());
        Instant now = clock.instant();
        Regimen regimen = medication.addRegimen(command.getDosingType(),
                command.getStartDate(), command.getEndDate(), now);
        regimen.replaceScheduleTimes(command.getTimes(), now);
        // 새로 만든 복용 시간은 DB 에 들어가야 id 가 생긴다. 응답에 id 를 담으려고 바로 반영한다.
        medicationRepository.flush();
        return regimen;
    }

    public Regimen getAccessibleRegimen(AccessScope scope, Long regimenId) {
        Optional<Regimen> foundRegimen = medicationRepository.findRegimenById(regimenId);
        if (!foundRegimen.isPresent()
                || !scope.canAccess(foundRegimen.get().getMedication().getUserId())) {
            throw new BusinessException(ErrorCode.REGIMEN_NOT_FOUND);
        }
        return foundRegimen.get();
    }

    /**
     * 요법의 기간과 복용 시간을 고친다.
     * 복용 시간은 diff 로 반영하므로(replaceScheduleTimes) 안 바뀐 시간의 복용 기록은 사라지지 않는다.
     */
    public Regimen update(AccessScope scope, Long regimenId, RegimenCommand command) {
        Regimen regimen = getAccessibleRegimen(scope, regimenId);
        Regimen.validateTimes(command.getDosingType(), command.getTimes());
        Instant now = clock.instant();
        regimen.updatePeriod(command.getStartDate(), command.getEndDate(), now);
        regimen.replaceScheduleTimes(command.getTimes(), now);
        medicationRepository.flush();
        return regimen;
    }
}
