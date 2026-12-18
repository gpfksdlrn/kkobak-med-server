package com.kkobak.server.domain.medication;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

import com.kkobak.server.global.exception.BusinessException;
import com.kkobak.server.global.exception.ErrorCode;

import org.hibernate.annotations.BatchSize;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 복약 요법: 한 약을 "언제부터 언제까지, 하루 몇 번" 먹는 한 번의 묶음.
 * 감기약을 11월에 6일, 12월에 또 6일 먹으면 요법이 둘이다 (약은 하나).
 * 종료일이 없으면(혈압약처럼) 끝나지 않는 요법이다.
 *
 * 날짜와 복용 시간이 약(Medication)이 아니라 여기 있는 이유: 요법마다 기간도 횟수도 다르다.
 * 약에 두면 12월 복용 시간을 고칠 때 11월 요법의 시간까지 바뀐다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "regimens")
public class Regimen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "medication_id")
    private Medication medication;

    @Enumerated(EnumType.STRING)
    @Column(name = "dosing_type", nullable = false)
    private DosingType dosingType;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "regimen", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("timeOfDay ASC")
    // 약 목록에서 요법마다 복용 시간을 따로 조회하지 않게(N+1) 여러 요법의 것을 한 번에 읽는다
    @BatchSize(size = 100)
    private List<Schedule> schedules = new ArrayList<>();

    public Regimen(Medication medication, DosingType dosingType,
                   LocalDate startDate, LocalDate endDate, Instant now) {
        validatePeriod(startDate, endDate);
        this.medication = medication;
        this.dosingType = dosingType;
        this.startDate = startDate;
        this.endDate = endDate;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * 복용 방식과 복용 시간이 맞는지 본다.
     * 정해진 시간 복용은 시간이 하나 이상 있어야 하고, 필요시 복용(PRN)은 시간이 없어야 한다 —
     * PRN 은 "필요할 때" 먹는 것이라 예정 시각이라는 개념 자체가 없다.
     */
    public static void validateTimes(DosingType dosingType, List<LocalTime> times) {
        boolean hasTimes = times != null && !times.isEmpty();
        if (dosingType == DosingType.SCHEDULED && !hasTimes) {
            throw new BusinessException(ErrorCode.INVALID_DOSING_TIMES);
        }
        if (dosingType == DosingType.AS_NEEDED && hasTimes) {
            throw new BusinessException(ErrorCode.INVALID_DOSING_TIMES);
        }
    }

    // 종료일이 시작일보다 빠르면 안 된다. 생성/수정 모두에서 쓰므로 public static 으로 둔다.
    public static void validatePeriod(LocalDate startDate, LocalDate endDate) {
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new BusinessException(ErrorCode.INVALID_MEDICATION_PERIOD);
        }
    }

    public void updatePeriod(LocalDate startDate, LocalDate endDate, Instant now) {
        validatePeriod(startDate, endDate);
        this.startDate = startDate;
        this.endDate = endDate;
        this.updatedAt = now;
    }

    // 그 날짜가 복용 기간(시작일 ~ 종료일) 안인가? 종료일이 없으면 시작일 이후는 모두 복용 기간이다.
    public boolean isActiveOn(LocalDate date) {
        if (date.isBefore(startDate)) {
            return false;
        }
        if (endDate != null && date.isAfter(endDate)) {
            return false;
        }
        return true;
    }

    public List<Schedule> getSchedules() {
        return Collections.unmodifiableList(schedules);
    }

    /**
     * 복용 시간 목록을 새 목록으로 맞춘다. 전부 지우고 다시 만들지 않고, 달라진 시간만 반영한다.
     * 이유: 스케줄을 지우면 그 스케줄의 복용 기록(dose_logs)도 같이 지워지기 때문에,
     * 안 바뀐 시간의 복용 기록이 사라지면 안 된다.
     * "08:00" 과 "08:00:00" 은 같은 시간으로 본다. (분 단위로 맞춘다)
     */
    public void replaceScheduleTimes(List<LocalTime> times, Instant now) {
        List<LocalTime> wantedTimes = new ArrayList<>();
        for (LocalTime time : times) {
            LocalTime minuteTime = time.truncatedTo(ChronoUnit.MINUTES);
            if (!wantedTimes.contains(minuteTime)) {
                wantedTimes.add(minuteTime);
            }
        }

        // 1) 새 목록에 없는 시간은 삭제
        Iterator<Schedule> iterator = schedules.iterator();
        while (iterator.hasNext()) {
            Schedule schedule = iterator.next();
            if (!wantedTimes.contains(schedule.getTimeOfDay())) {
                iterator.remove();
            }
        }

        // 2) 아직 없는 시간만 추가
        for (LocalTime wantedTime : wantedTimes) {
            boolean isExisting = false;
            for (Schedule schedule : schedules) {
                if (schedule.getTimeOfDay().equals(wantedTime)) {
                    isExisting = true;
                }
            }
            if (!isExisting) {
                schedules.add(new Schedule(this, wantedTime, now));
            }
        }

        // 3) 시간순으로 맞춘다. DB 에서 읽을 때는 @OrderBy 가 해 주지만, 방금 만든 요법은
        //    넣은 순서 그대로라 요청 순서("20:00", "08:00")가 그대로 응답에 나간다.
        Collections.sort(schedules, new Comparator<Schedule>() {
            @Override
            public int compare(Schedule left, Schedule right) {
                return left.getTimeOfDay().compareTo(right.getTimeOfDay());
            }
        });

        this.updatedAt = now;
    }
}
