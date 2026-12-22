package com.kkobak.server.presentation.medication;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.kkobak.server.application.medication.MedicationResult;
import com.kkobak.server.application.medication.RegimenResult;
import com.kkobak.server.domain.medication.MealTiming;
import com.kkobak.server.domain.medication.MedicationStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 약 응답 본문. 복용 기간과 시간은 요법(regimens)에 들어 있다.
 *
 * startDate / endDate / schedules 는 과도기 필드다. 지금 프론트가 그 셋을 쓰고 있어서,
 * 서버만 먼저 배포해도 화면이 깨지지 않도록 가장 최근 요법에서 꺼내 함께 내려준다.
 * 프론트가 regimens 로 다 옮긴 뒤 별도 작업에서 제거한다.
 */
@Getter
@RequiredArgsConstructor
public class MedicationResponse {

    private final Long id;
    private final String name;
    private final String dosageText;
    private final MealTiming mealTiming;
    private final MedicationStatus status;
    private final List<RegimenResponse> regimens;
    private final Instant createdAt;
    private final Instant updatedAt;
    // 목록에서 치운 시각. 안 치운 약은 null.
    private final Instant deletedAt;
    // 지난 약 목록에서만 채운다 (그 밖에는 null)
    private final Long doseLogCount;

    // 아래 셋은 과도기 필드 (가장 최근 요법에서 꺼낸 값). 요법이 없으면 null / 빈 배열이다.
    private final LocalDate startDate;
    private final LocalDate endDate;
    private final List<RegimenResponse.ScheduleResponse> schedules;

    public static MedicationResponse from(MedicationResult result) {
        LocalDate startDate = null;
        LocalDate endDate = null;
        List<RegimenResponse.ScheduleResponse> schedules = new ArrayList<>();

        Optional<RegimenResult> latestRegimen = result.getLatestRegimen();
        if (latestRegimen.isPresent()) {
            startDate = latestRegimen.get().getStartDate();
            endDate = latestRegimen.get().getEndDate();
            schedules = RegimenResponse.schedulesOf(latestRegimen.get());
        }

        return new MedicationResponse(result.getId(), result.getName(), result.getDosageText(),
                result.getMealTiming(), result.getStatus(), RegimenResponse.fromList(result.getRegimens()),
                result.getCreatedAt(), result.getUpdatedAt(), result.getDeletedAt(), result.getDoseLogCount(),
                startDate, endDate, schedules);
    }

    public static List<MedicationResponse> fromList(List<MedicationResult> results) {
        List<MedicationResponse> responses = new ArrayList<>();
        for (MedicationResult result : results) {
            responses.add(from(result));
        }
        return responses;
    }
}
