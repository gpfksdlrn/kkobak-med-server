package com.kkobak.server.application.medication;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.kkobak.server.domain.medication.MealTiming;
import com.kkobak.server.domain.medication.Medication;
import com.kkobak.server.domain.medication.MedicationStatus;
import com.kkobak.server.domain.medication.Regimen;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// Facade 가 돌려주는 결과. Entity 를 트랜잭션 밖(Controller)으로 내보내지 않으려고 값만 복사해 담는다.
@Getter
@RequiredArgsConstructor
public class MedicationResult {

    private final Long id;
    private final String name;
    private final String dosageText;
    private final MealTiming mealTiming;
    private final MedicationStatus status;
    private final List<RegimenResult> regimens;
    private final Instant createdAt;
    private final Instant updatedAt;
    // 목록에서 치운 시각. 안 치운 약은 null.
    private final Instant deletedAt;
    // 지난 약 목록에서만 채운다 (그 밖에는 null) — 복구할지 판단하라고 보여주는 복용 기록 개수
    private final Long doseLogCount;

    /**
     * date: 복용 상태를 판정할 기준 날짜. 서버는 '오늘'을 모르므로 클라이언트가 보낸 날짜를 쓴다.
     * date 가 없으면 상태를 판정하지 않고 null 로 둔다 — 서버가 '오늘'을 멋대로 정하면 안 되기 때문.
     * (과도기: 아직 date 를 보내지 않는 프론트가 있어서 date 는 선택값이다)
     */
    public static MedicationResult from(Medication medication, LocalDate date) {
        return from(medication, date, null);
    }

    // doseLogCount: 지난 약 목록에서만 넘긴다. 그 밖에는 null 이다.
    public static MedicationResult from(Medication medication, LocalDate date, Long doseLogCount) {
        MedicationStatus status = null;
        if (date != null) {
            status = medication.statusOn(date);
        }
        return new MedicationResult(medication.getId(), medication.getName(), medication.getDosageText(),
                medication.getMealTiming(), status,
                RegimenResult.fromList(medication.getRegimens()),
                medication.getCreatedAt(), medication.getUpdatedAt(),
                medication.getDeletedAt(), doseLogCount);
    }

    public static List<MedicationResult> fromList(List<Medication> medications, LocalDate date) {
        List<MedicationResult> results = new ArrayList<>();
        for (Medication medication : medications) {
            results.add(from(medication, date));
        }
        return results;
    }

    /** 가장 최근에 시작한 요법. 과도기 응답 필드(startDate 등)를 채울 때 쓴다. */
    public Optional<RegimenResult> getLatestRegimen() {
        if (regimens.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(regimens.get(regimens.size() - 1));
    }

    // Regimen 을 직접 담아 돌려줘야 할 때 (요법 등록/수정 응답)
    public static RegimenResult regimenOf(Regimen regimen) {
        return RegimenResult.from(regimen);
    }
}
