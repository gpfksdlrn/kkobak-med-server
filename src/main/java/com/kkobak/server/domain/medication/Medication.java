package com.kkobak.server.domain.medication;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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
     * 지금(1단계)은 약 하나에 요법이 하나다. 응답 모양을 바꾸지 않으려고 그 하나를 꺼내 쓴다.
     * 2단계에서 한 약에 요법을 여러 개 등록할 수 있게 되면 이 메서드를 쓰는 곳을 모두 걷어낸다.
     */
    public Regimen getOnlyRegimen() {
        if (regimens.isEmpty()) {
            throw new IllegalStateException("약에는 복약 요법이 최소 하나 있어야 한다. medicationId=" + id);
        }
        return regimens.get(0);
    }
}
