package com.kkobak.server.domain.medication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.kkobak.server.global.exception.BusinessException;
import com.kkobak.server.global.exception.ErrorCode;

// Spring 도 DB 도 없는 순수 도메인 규칙 테스트.
// 복용 기간과 복용 시간은 약이 아니라 복약 요법(Regimen)의 규칙이다 (V6 에서 옮겼다).
class RegimenTest {

    private static final Instant NOW = Instant.parse("2026-11-01T00:00:00Z");

    private Medication createMedication() {
        return new Medication(1L, "타이레놀", "1정", MealTiming.AFTER_MEAL, NOW);
    }

    private Regimen createRegimen(LocalDate startDate, LocalDate endDate) {
        return createMedication().addRegimen(DosingType.SCHEDULED, startDate, endDate, NOW);
    }

    private List<LocalTime> timesOf(Regimen regimen) {
        List<LocalTime> times = new ArrayList<>();
        for (Schedule schedule : regimen.getSchedules()) {
            times.add(schedule.getTimeOfDay());
        }
        return times;
    }

    @Test
    void 종료일이_시작일보다_빠르면_요법을_만들_수_없다() {
        assertThatThrownBy(() -> createRegimen(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 1)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_MEDICATION_PERIOD);
    }

    @Test
    void 종료일이_없는_요법은_만들_수_있다() {
        Regimen regimen = createRegimen(LocalDate.of(2026, 11, 1), null);

        assertThat(regimen.getEndDate()).isNull();
    }

    @Test
    void 복용_시간을_처음_지정하면_모두_추가된다() {
        Regimen regimen = createRegimen(LocalDate.of(2026, 11, 1), null);

        regimen.replaceScheduleTimes(Arrays.asList(LocalTime.of(8, 0), LocalTime.of(20, 0)), NOW);

        assertThat(timesOf(regimen)).containsExactlyInAnyOrder(LocalTime.of(8, 0), LocalTime.of(20, 0));
    }

    @Test
    void 복용_시간을_바꿔도_안_바뀐_시간의_스케줄_객체는_그대로_유지된다() {
        Regimen regimen = createRegimen(LocalDate.of(2026, 11, 1), null);
        regimen.replaceScheduleTimes(Arrays.asList(LocalTime.of(8, 0), LocalTime.of(20, 0)), NOW);
        Schedule morningSchedule = regimen.getSchedules().get(0);

        regimen.replaceScheduleTimes(Arrays.asList(LocalTime.of(8, 0), LocalTime.of(12, 30)), NOW);

        assertThat(timesOf(regimen)).containsExactlyInAnyOrder(LocalTime.of(8, 0), LocalTime.of(12, 30));
        // 같은 객체(=같은 DB 행)여야 그 스케줄의 복용 기록이 지워지지 않는다
        assertThat(regimen.getSchedules()).contains(morningSchedule);
    }

    @Test
    void 중복된_시간과_초_단위_차이는_같은_시간으로_본다() {
        Regimen regimen = createRegimen(LocalDate.of(2026, 11, 1), null);

        regimen.replaceScheduleTimes(
                Arrays.asList(LocalTime.of(8, 0), LocalTime.of(8, 0, 0), LocalTime.of(8, 0, 30)), NOW);

        assertThat(timesOf(regimen)).containsExactly(LocalTime.of(8, 0));
    }

    @Test
    void 빈_목록으로_바꾸면_모든_복용_시간이_삭제된다() {
        Regimen regimen = createRegimen(LocalDate.of(2026, 11, 1), null);
        regimen.replaceScheduleTimes(Arrays.asList(LocalTime.of(8, 0)), NOW);

        regimen.replaceScheduleTimes(new ArrayList<LocalTime>(), NOW);

        assertThat(regimen.getSchedules()).isEmpty();
    }

    @Test
    void 복용_기간_안의_날짜면_복용_중이다() {
        Regimen regimen = createRegimen(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThat(regimen.isActiveOn(LocalDate.of(2026, 11, 1))).isTrue();
        assertThat(regimen.isActiveOn(LocalDate.of(2026, 11, 15))).isTrue();
        assertThat(regimen.isActiveOn(LocalDate.of(2026, 11, 30))).isTrue();
    }

    @Test
    void 시작일_전이나_종료일_후는_복용_중이_아니다() {
        Regimen regimen = createRegimen(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThat(regimen.isActiveOn(LocalDate.of(2026, 10, 31))).isFalse();
        assertThat(regimen.isActiveOn(LocalDate.of(2026, 12, 1))).isFalse();
    }

    @Test
    void 종료일이_없으면_시작일_이후는_모두_복용_중이다() {
        Regimen regimen = createRegimen(LocalDate.of(2026, 11, 1), null);

        assertThat(regimen.isActiveOn(LocalDate.of(2030, 1, 1))).isTrue();
        assertThat(regimen.isActiveOn(LocalDate.of(2026, 10, 31))).isFalse();
    }

    // 경계값: 종료일이 시작일과 같은 하루짜리 요법은 허용 (isBefore 이지 isBeforeOrEqual 이 아니다)
    @Test
    void 종료일이_시작일과_같은_하루짜리_요법은_만들_수_있고_그날만_복용_중이다() {
        LocalDate day = LocalDate.of(2026, 11, 5);
        Regimen regimen = createRegimen(day, day);

        assertThat(regimen.isActiveOn(day.minusDays(1))).isFalse();
        assertThat(regimen.isActiveOn(day)).isTrue();
        assertThat(regimen.isActiveOn(day.plusDays(1))).isFalse();
    }

    @Test
    void 기간을_수정하면_값과_수정시각이_바뀐다() {
        Regimen regimen = createRegimen(LocalDate.of(2026, 11, 1), null);
        Instant later = Instant.parse("2026-11-02T00:00:00Z");

        regimen.updatePeriod(LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 30), later);

        assertThat(regimen.getStartDate()).isEqualTo(LocalDate.of(2026, 11, 2));
        assertThat(regimen.getEndDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(regimen.getUpdatedAt()).isEqualTo(later);
        assertThat(regimen.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void 기간을_수정할_때_종료일이_시작일보다_빠르면_예외가_나고_기존_값은_바뀌지_않는다() {
        Regimen regimen = createRegimen(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThatThrownBy(() -> regimen.updatePeriod(
                LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 1), NOW))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_MEDICATION_PERIOD);

        assertThat(regimen.getStartDate()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(regimen.getEndDate()).isEqualTo(LocalDate.of(2026, 11, 30));
    }

    @Test
    void 새_요법은_기본이_정해진_시간_복용이다() {
        Regimen regimen = createRegimen(LocalDate.of(2026, 11, 1), null);

        assertThat(regimen.getDosingType()).isEqualTo(DosingType.SCHEDULED);
    }
}
