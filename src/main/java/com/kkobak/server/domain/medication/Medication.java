package com.kkobak.server.domain.medication;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.hibernate.annotations.BatchSize;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 약의 정체: 이름, 복용량, 식전/식후. "언제부터 언제까지 하루 몇 번" 은 복약 요법(Regimen)이 들고 있다.
 * 감기약을 11월에 먹고 12월에 또 먹으면 이 행은 하나, 요법이 둘이다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "medications")
public class Medication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 다른 도메인(User)은 객체가 아니라 id 로만 가리킨다. 도메인끼리 서로 엉키지 않게 하려는 것.
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false)
    private String name;

    @Column(name = "dosage_text")
    private String dosageText;

    @Enumerated(EnumType.STRING)
    @Column(name = "meal_timing", nullable = false)
    private MealTiming mealTiming;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // 목록에서 치운 시각. null 이면 안 치운 약이다.
    // 행을 진짜로 지우지 않는 이유: FK 가 전부 CASCADE 라 복용 기록까지 함께 사라진다.
    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "medication", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("startDate ASC, id ASC")
    @BatchSize(size = 100)
    private List<Regimen> regimens = new ArrayList<>();

    public Medication(Long userId, String name, String dosageText, MealTiming mealTiming, Instant now) {
        this.userId = userId;
        this.name = name;
        this.dosageText = dosageText;
        this.mealTiming = mealTiming;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String name, String dosageText, MealTiming mealTiming, Instant now) {
        this.name = name;
        this.dosageText = dosageText;
        this.mealTiming = mealTiming;
        this.updatedAt = now;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    // 목록에서 치운다. 요법·복용 시간·복용 기록은 그대로 남는다.
    public void softDelete(Instant now) {
        this.deletedAt = now;
        this.updatedAt = now;
    }

    // 지난 약에서 되살린다. id 가 그대로라 예전 복용 기록이 그대로 이어진다.
    public void restore(Instant now) {
        this.deletedAt = null;
        this.updatedAt = now;
    }

    public List<Regimen> getRegimens() {
        return Collections.unmodifiableList(regimens);
    }

    // 요법을 추가하는 유일한 길. Regimen 이 약을 가리키므로 양쪽을 여기서 한 번에 맞춘다.
    public Regimen addRegimen(DosingType dosingType, LocalDate startDate, LocalDate endDate, Instant now) {
        Regimen regimen = new Regimen(this, dosingType, startDate, endDate, now);
        regimens.add(regimen);
        this.updatedAt = now;
        return regimen;
    }

    /**
     * 그 날짜 기준의 복용 상태. 저장하지 않고 요법들을 훑어서 계산한다.
     * '오늘'은 서버가 정하지 않고 클라이언트가 보낸 날짜를 쓴다 (프로젝트 규칙).
     */
    public MedicationStatus statusOn(LocalDate date) {
        if (regimens.isEmpty()) {
            return MedicationStatus.NO_REGIMEN;
        }
        for (Regimen regimen : regimens) {
            if (regimen.isActiveOn(date)) {
                return MedicationStatus.ONGOING;
            }
        }
        return MedicationStatus.FINISHED;
    }

    /**
     * 가장 최근에 시작한 요법. 요법이 없으면 비어 있다.
     * 목록 화면에서 "마지막으로 어떻게 먹었나" 를 보여줄 때와, 과도기 응답 필드를 채울 때 쓴다.
     */
    public Optional<Regimen> getLatestRegimen() {
        if (regimens.isEmpty()) {
            return Optional.empty();
        }
        // @OrderBy("startDate ASC, id ASC") 라 마지막 것이 가장 최근이다
        return Optional.of(regimens.get(regimens.size() - 1));
    }
}
