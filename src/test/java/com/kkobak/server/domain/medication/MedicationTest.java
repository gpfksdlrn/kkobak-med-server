package com.kkobak.server.domain.medication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

// Spring 도 DB 도 없는 순수 도메인 규칙 테스트.
// 약은 "정체"(이름/복용량/식전후)만 들고 있다. 기간과 복용 시간 규칙은 RegimenTest 에 있다.
class MedicationTest {

    private static final Instant NOW = Instant.parse("2026-11-01T00:00:00Z");

    private Medication createMedication() {
        return new Medication(1L, "타이레놀", "1정", MealTiming.AFTER_MEAL, NOW);
    }

    @Test
    void 약_정보를_수정하면_값과_수정시각이_바뀐다() {
        Medication medication = createMedication();
        Instant later = Instant.parse("2026-11-02T00:00:00Z");

        medication.update("이부프로펜", "2정", MealTiming.BEFORE_MEAL, later);

        assertThat(medication.getName()).isEqualTo("이부프로펜");
        assertThat(medication.getDosageText()).isEqualTo("2정");
        assertThat(medication.getMealTiming()).isEqualTo(MealTiming.BEFORE_MEAL);
        assertThat(medication.getUpdatedAt()).isEqualTo(later);
        assertThat(medication.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void 요법을_추가하면_약의_요법_목록에_담기고_약을_가리킨다() {
        Medication medication = createMedication();

        Regimen regimen = medication.addRegimen(DosingType.SCHEDULED,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10), NOW);

        assertThat(medication.getRegimens()).containsExactly(regimen);
        assertThat(regimen.getMedication()).isSameAs(medication);
    }

    // 같은 약을 11월에 먹고 12월에 또 먹으면 약은 하나, 요법이 둘이다. 이게 V6 분리의 목적이다.
    @Test
    void 같은_약에_요법을_여러_개_붙일_수_있다() {
        Medication medication = createMedication();

        medication.addRegimen(DosingType.SCHEDULED,
                LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 10), NOW);
        medication.addRegimen(DosingType.SCHEDULED,
                LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 13), NOW);

        assertThat(medication.getRegimens()).hasSize(2);
    }

    @Test
    void 요법_목록은_바깥에서_직접_바꿀_수_없다() {
        Medication medication = createMedication();

        assertThatThrownBy(() -> medication.getRegimens().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    // 잡는 버그: 요법을 아직 등록하지 않은 약이 "복용 종료"로 보여서, 지난 약 목록에 섞이는 것
    @Test
    void 요법이_없는_약의_상태는_NO_REGIMEN_이다() {
        Medication medication = createMedication();

        assertThat(medication.statusOn(LocalDate.of(2026, 11, 1))).isEqualTo(MedicationStatus.NO_REGIMEN);
        assertThat(medication.getLatestRegimen()).isEmpty();
    }

    // 잡는 버그: 요법 여러 개 중 하나만 보고 상태를 정해서, 다시 복용 중인 약이 "복용 종료"로 남는 것
    @Test
    void 요법_하나라도_그_날짜의_복용_기간이면_상태는_ONGOING_이다() {
        Medication medication = createMedication();
        medication.addRegimen(DosingType.SCHEDULED,
                LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 10), NOW);
        medication.addRegimen(DosingType.SCHEDULED,
                LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 13), NOW);

        // 11월 요법은 끝났지만 12월 요법의 기간이라 복용 중이다
        assertThat(medication.statusOn(LocalDate.of(2026, 12, 10))).isEqualTo(MedicationStatus.ONGOING);
        // 두 요법 사이의 날짜는 어느 기간도 아니라 복용 종료다
        assertThat(medication.statusOn(LocalDate.of(2026, 11, 20))).isEqualTo(MedicationStatus.FINISHED);
    }

    // 잡는 버그: 가장 최근 요법 대신 첫 요법을 집어서, 목록에 지난달 복용 시간이 뜨는 것
    @Test
    void 가장_최근_요법은_시작일이_늦은_요법이다() {
        Medication medication = createMedication();
        medication.addRegimen(DosingType.SCHEDULED,
                LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 10), NOW);
        Regimen december = medication.addRegimen(DosingType.SCHEDULED,
                LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 13), NOW);

        assertThat(medication.getLatestRegimen()).containsSame(december);
    }
}
