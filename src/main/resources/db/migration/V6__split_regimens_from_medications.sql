-- 약(medications)이 "약의 정체"와 "복약 요법"을 겸하고 있어서 둘로 나눈다.
--
-- 왜: 감기약을 11월에 먹고 12월에 또 먹을 때 지금은 날짜만 고치게 되는데, 그러면 11월 복용 기록이
--     화면에서 사라진다 (그 날짜에 "활성인 약"을 먼저 찾아서 기록을 붙이는 구조라서).
--     요법을 분리하면 과거 요법이 자기 날짜를 영원히 유지하고, 새 복용은 새 요법으로 추가된다.
--
-- 복용 시간(schedules)도 요법으로 내려간다: 11월엔 하루 3번, 12월엔 2번일 수 있다.
-- 복용 시간은 약의 성질이 아니라 그 요법의 성질이다.
--
-- dosing_type 은 이번에 컬럼만 만들고 값은 전부 SCHEDULED 다. 필요시 복용(PRN)은 나중에 코드만 올린다
-- (dose_logs 를 두 번 건드리지 않으려고 자리를 미리 판다).

-- 1) 복약 요법
CREATE TABLE regimens (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    medication_id BIGINT      NOT NULL REFERENCES medications (id) ON DELETE CASCADE,
    dosing_type   VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',  -- SCHEDULED: 정해진 시간, AS_NEEDED: 필요시(PRN)
    start_date    DATE        NOT NULL,
    end_date      DATE,                                      -- NULL 이면 끝나지 않는 요법 (혈압약 등)
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT ck_regimens_dosing_type CHECK (dosing_type IN ('SCHEDULED', 'AS_NEEDED')),
    CONSTRAINT ck_regimens_period CHECK (end_date IS NULL OR end_date >= start_date)
);

-- 2) 기존 약 하나당 요법 하나를 만들어 날짜를 옮긴다
INSERT INTO regimens (medication_id, dosing_type, start_date, end_date, created_at, updated_at)
SELECT id, 'SCHEDULED', start_date, end_date, created_at, updated_at
FROM medications;

-- 3) 복용 시간을 요법에 다시 매단다
ALTER TABLE schedules ADD COLUMN regimen_id BIGINT REFERENCES regimens (id) ON DELETE CASCADE;

UPDATE schedules s
SET regimen_id = r.id
FROM regimens r
WHERE r.medication_id = s.medication_id;

ALTER TABLE schedules ALTER COLUMN regimen_id SET NOT NULL;

-- 4) 복용 기록도 요법을 직접 가리키게 한다.
--    PRN 기록은 복용 시간이 없어서(schedule_id IS NULL) 약까지 거슬러 올라갈 길이 끊기기 때문에 필요하다.
ALTER TABLE dose_logs ADD COLUMN regimen_id BIGINT REFERENCES regimens (id) ON DELETE CASCADE;

UPDATE dose_logs d
SET regimen_id = s.regimen_id
FROM schedules s
WHERE s.id = d.schedule_id;

ALTER TABLE dose_logs ALTER COLUMN regimen_id SET NOT NULL;

-- PRN 은 복용 시간이 없다. 기존 UNIQUE (schedule_id, scheduled_date) 는 그대로 둔다 —
-- PostgreSQL 은 NULL 을 서로 다른 값으로 보므로(NULLS DISTINCT) PRN 기록은 같은 날 여러 개 들어가도
-- 충돌하지 않고, 정해진 시간 복용은 여전히 하루 한 건으로 막힌다.
ALTER TABLE dose_logs ALTER COLUMN schedule_id DROP NOT NULL;

-- 5) 옛 열 정리. 여기부터는 되돌릴 수 없다 (위 2~4 번이 끝나고 행 수를 확인한 뒤에 운영에 적용한다)
ALTER TABLE schedules DROP CONSTRAINT uk_schedules_medication_time;
ALTER TABLE schedules ADD CONSTRAINT uk_schedules_regimen_time UNIQUE (regimen_id, time_of_day);
ALTER TABLE schedules DROP COLUMN medication_id;

ALTER TABLE medications DROP CONSTRAINT ck_medications_period;
ALTER TABLE medications DROP COLUMN start_date;
ALTER TABLE medications DROP COLUMN end_date;

CREATE INDEX idx_regimens_medication_id ON regimens (medication_id);
CREATE INDEX idx_dose_logs_regimen_date ON dose_logs (regimen_id, scheduled_date);
