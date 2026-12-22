package com.kkobak.server.infrastructure.medication;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.kkobak.server.domain.medication.Medication;
import com.kkobak.server.domain.medication.MedicationRepository;
import com.kkobak.server.domain.medication.Regimen;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class MedicationRepositoryAdapter implements MedicationRepository {

    private final MedicationJpaRepository medicationJpaRepository;

    @Override
    public Medication save(Medication medication) {
        return medicationJpaRepository.save(medication);
    }

    @Override
    public Optional<Medication> findById(Long id) {
        return medicationJpaRepository.findById(id);
    }

    @Override
    public List<Medication> findAllByUserId(Long userId) {
        return medicationJpaRepository.findAllWithRegimensByUserId(userId);
    }

    @Override
    public List<Medication> findAllDeletedByUserId(Long userId) {
        return medicationJpaRepository.findAllDeletedWithRegimensByUserId(userId);
    }

    @Override
    public Optional<Medication> findByUserIdAndName(Long userId, String name) {
        return medicationJpaRepository.findByUserIdAndName(userId, name);
    }

    @Override
    public Optional<Medication> findByScheduleId(Long scheduleId) {
        return medicationJpaRepository.findByScheduleId(scheduleId);
    }

    @Override
    public Optional<Regimen> findRegimenById(Long regimenId) {
        return medicationJpaRepository.findRegimenById(regimenId);
    }

    @Override
    public Optional<Regimen> findRegimenByScheduleId(Long scheduleId) {
        return medicationJpaRepository.findRegimenByScheduleId(scheduleId);
    }

    @Override
    public void flush() {
        medicationJpaRepository.flush();
    }
}
