package com.kkobak.server.infrastructure.medication;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import com.kkobak.server.TestcontainersConfiguration;
import com.kkobak.server.domain.doselog.DoseLog;
import com.kkobak.server.domain.doselog.DoseLogRepository;
import com.kkobak.server.infrastructure.doselog.DoseLogRepositoryAdapter;
import com.kkobak.server.domain.medication.DosingType;
import com.kkobak.server.domain.medication.MealTiming;
import com.kkobak.server.domain.medication.Medication;
import com.kkobak.server.domain.medication.MedicationRepository;
import com.kkobak.server.domain.medication.Regimen;
import com.kkobak.server.domain.medication.Schedule;
import com.kkobak.server.domain.user.User;
import com.kkobak.server.domain.user.UserRepository;
import com.kkobak.server.infrastructure.user.UserRepositoryAdapter;

import jakarta.persistence.EntityManager;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TestcontainersConfiguration.class, MedicationRepositoryAdapter.class,
        DoseLogRepositoryAdapter.class, UserRepositoryAdapter.class})
class MedicationRepositoryAdapterTest {

    private static final Instant USER_CREATED_AT = Instant.parse("2026-11-01T00:00:00Z");

    private static final Instant NOW = Instant.parse("2026-11-01T00:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 1);

    @Autowired
    private MedicationRepository medicationRepository;

    @Autowired
    private DoseLogRepository doseLogRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    private Long userId;

    @BeforeEach
    void 사용자를_만든다() {
        userId = userRepository.save(new User("owner@example.com", "주인", "sub-owner", USER_CREATED_AT)).getId();
    }

    // DB 에 보내고(flush) 영속성 컨텍스트 캐시를 비워서(clear), 다음 조회가 진짜 DB 에서 읽어오게 한다
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    // 기간과 복용 시간은 약이 아니라 복약 요법(Regimen)에 붙는다
    private Medication saveMedication(String name, LocalDate startDate, LocalDate endDate, LocalTime... times) {
        Medication medication = new Medication(userId, name, "1정", MealTiming.NONE, NOW);
        Regimen regimen = medication.addRegimen(DosingType.SCHEDULED, startDate, endDate, NOW);
        regimen.replaceScheduleTimes(Arrays.asList(times), NOW);
        return medicationRepository.save(medication);
    }

    // 이 테스트의 약들은 요법을 하나만 갖도록 만든다 (여러 요법은 RegimenApiTest 에서 본다)
    private Regimen regimenOf(Medication medication) {
        return medication.getRegimens().get(0);
    }

    private List<Schedule> schedulesOf(Medication medication) {
        return medication.getRegimens().get(0).getSchedules();
    }

    @Test
    void 약을_저장하면_복용_시간도_함께_저장된다() {
        Medication saved = saveMedication("타이레놀", TODAY, null, LocalTime.of(8, 0), LocalTime.of(20, 0));
        flushAndClear();

        Medication found = medicationRepository.findById(saved.getId()).orElseThrow();

        assertThat(schedulesOf(found)).hasSize(2);
        assertThat(schedulesOf(found).get(0).getTimeOfDay()).isEqualTo(LocalTime.of(8, 0));
    }

    @Test
    void 다른_사용자의_약은_조회되지_않는다() {
        Long otherUserId = userRepository.save(new User("other@example.com", "남", "sub-other", USER_CREATED_AT)).getId();
        Medication othersMedication = new Medication(otherUserId, "남의약", null, MealTiming.NONE, NOW);
        othersMedication.addRegimen(DosingType.SCHEDULED, TODAY, null, NOW);
        medicationRepository.save(othersMedication);
        saveMedication("내약", TODAY, null, LocalTime.of(8, 0));
        flushAndClear();

        assertThat(medicationRepository.findAllByUserId(userId)).extracting(Medication::getName)
                .containsExactly("내약");
    }

    // 잡는 버그(이 기능의 핵심): 약을 치웠더니 복용 기록까지 CASCADE 로 사라지는 것
    @Test
    void 약을_치워도_복용_시간과_복용_기록은_남는다() {
        Medication saved = saveMedication("타이레놀", TODAY, null, LocalTime.of(8, 0));
        Long scheduleId = schedulesOf(saved).get(0).getId();
        doseLogRepository.save(new DoseLog(regimenOf(saved).getId(), scheduleId, TODAY, NOW));
        flushAndClear();

        medicationRepository.findById(saved.getId()).orElseThrow().softDelete(NOW);
        flushAndClear();

        // 행은 그대로 있고 치운 시각만 남는다
        Medication reloaded = medicationRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.isDeleted()).isTrue();
        assertThat(schedulesOf(reloaded)).hasSize(1);
        assertThat(doseLogRepository.findByScheduleIdAndScheduledDate(scheduleId, TODAY)).isPresent();
    }

    // 한 곳만 필터를 빠뜨려도 치운 약이 유령처럼 다시 나타난다. 조회 경로마다 확인한다.
    @Test
    void 치운_약은_약_목록과_복용_시간_조회에서_빠지고_지난_약_목록에만_나온다() {
        Medication kept = saveMedication("계속먹는약", TODAY, null, LocalTime.of(8, 0));
        Medication removed = saveMedication("치운약", TODAY, null, LocalTime.of(9, 0));
        Long removedScheduleId = schedulesOf(removed).get(0).getId();
        Long removedRegimenId = regimenOf(removed).getId();
        flushAndClear();

        medicationRepository.findById(removed.getId()).orElseThrow().softDelete(NOW);
        flushAndClear();

        assertThat(medicationRepository.findAllByUserId(userId)).extracting(Medication::getName)
                .containsExactly("계속먹는약");
        assertThat(medicationRepository.findAllDeletedByUserId(userId)).extracting(Medication::getName)
                .containsExactly("치운약");
        // 복용 체크 경로: 치운 약의 복용 시간으로는 약도 요법도 찾을 수 없어야 한다
        assertThat(medicationRepository.findByScheduleId(removedScheduleId)).isEmpty();
        assertThat(medicationRepository.findRegimenByScheduleId(removedScheduleId)).isEmpty();
        assertThat(medicationRepository.findRegimenById(removedRegimenId)).isEmpty();
        // 복구하려면 치운 약도 id 로는 찾을 수 있어야 한다
        assertThat(medicationRepository.findById(removed.getId())).isPresent();
        assertThat(medicationRepository.findById(kept.getId())).isPresent();
    }

    // 같은 이름 재등록을 막으려면 치운 약도 찾아야 한다
    @Test
    void 이름으로_약을_찾을_때는_치운_약도_센다() {
        Medication saved = saveMedication("타이레놀", TODAY, null, LocalTime.of(8, 0));
        flushAndClear();
        medicationRepository.findById(saved.getId()).orElseThrow().softDelete(NOW);
        flushAndClear();

        assertThat(medicationRepository.findByUserIdAndName(userId, "타이레놀")).isPresent();
        assertThat(medicationRepository.findByUserIdAndName(userId, "이부프로펜")).isEmpty();
    }

    @Test
    void 복용_시간을_수정해도_안_바뀐_시간의_복용_기록은_남는다() {
        Medication saved = saveMedication("타이레놀", TODAY, null, LocalTime.of(8, 0), LocalTime.of(20, 0));
        Long regimenId = regimenOf(saved).getId();
        Long morningScheduleId = schedulesOf(saved).get(0).getId();
        Long eveningScheduleId = schedulesOf(saved).get(1).getId();
        doseLogRepository.save(new DoseLog(regimenId, morningScheduleId, TODAY, NOW));
        doseLogRepository.save(new DoseLog(regimenId, eveningScheduleId, TODAY, NOW));
        flushAndClear();

        // 20:00 을 빼고 12:30 을 추가한다. 08:00 은 그대로.
        Medication found = medicationRepository.findById(saved.getId()).orElseThrow();
        regimenOf(found).replaceScheduleTimes(Arrays.asList(LocalTime.of(8, 0), LocalTime.of(12, 30)), NOW);
        medicationRepository.save(found);
        flushAndClear();

        Medication reloaded = medicationRepository.findById(saved.getId()).orElseThrow();
        assertThat(schedulesOf(reloaded)).extracting(schedule -> schedule.getTimeOfDay())
                .containsExactly(LocalTime.of(8, 0), LocalTime.of(12, 30));
        assertThat(doseLogRepository.findByScheduleIdAndScheduledDate(morningScheduleId, TODAY)).isPresent();
        assertThat(doseLogRepository.findByScheduleIdAndScheduledDate(eveningScheduleId, TODAY)).isEmpty();
    }

    @Test
    void 복용_시간_id로_그_시간이_속한_약을_찾을_수_있다() {
        Medication saved = saveMedication("타이레놀", TODAY, null, LocalTime.of(8, 0), LocalTime.of(20, 0));
        Long eveningScheduleId = schedulesOf(saved).get(1).getId();
        flushAndClear();

        Medication found = medicationRepository.findByScheduleId(eveningScheduleId).orElseThrow();

        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(medicationRepository.findByScheduleId(-1L)).isEmpty();
    }

    // 약 목록은 복용 시간이 여러 개여도 약 한 건으로 한 번만 나와야 한다 (join fetch 중복 제거)
    @Test
    void 복용_시간이_여러_개인_약도_목록에는_한_번만_나온다() {
        saveMedication("하루세번", TODAY, null, LocalTime.of(8, 0), LocalTime.of(13, 0), LocalTime.of(20, 0));
        flushAndClear();

        assertThat(medicationRepository.findAllByUserId(userId)).hasSize(1);
    }

    // 잡는 버그: 약 목록에 정렬이 없어 새로고침마다 순서가 바뀌는 것.
    // 저장 순서(id 순)와 등록 시각 순서를 일부러 다르게 해서, "우연히 맞는 순서"로는 통과하지 못하게 한다.
    @Test
    void 약_목록은_최근_등록순으로_정렬된다() {
        Instant nine = Instant.parse("2026-11-01T09:00:00Z");
        Instant ten = Instant.parse("2026-11-01T10:00:00Z");
        Instant eleven = Instant.parse("2026-11-01T11:00:00Z");
        saveMedicationCreatedAt("10시등록", ten);
        saveMedicationCreatedAt("9시등록", nine);
        saveMedicationCreatedAt("11시등록", eleven);
        flushAndClear();

        assertThat(medicationRepository.findAllByUserId(userId)).extracting(Medication::getName)
                .containsExactly("11시등록", "10시등록", "9시등록");
    }

    private void saveMedicationCreatedAt(String name, Instant createdAt) {
        Medication medication = new Medication(userId, name, null, MealTiming.NONE, createdAt);
        medication.addRegimen(DosingType.SCHEDULED, TODAY, null, createdAt)
                .replaceScheduleTimes(Arrays.asList(LocalTime.of(8, 0)), createdAt);
        medicationRepository.save(medication);
    }
}
