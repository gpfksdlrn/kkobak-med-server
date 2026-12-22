-- 약 삭제를 물리 삭제에서 소프트 삭제로 바꾼다.
-- 이유: 약 행을 지우면 FK 가 전부 ON DELETE CASCADE 라 요법·복용 시간·복용 기록까지 함께 사라진다.
-- 사용자는 "목록에서 치운다"는 뜻으로 삭제를 누르는데, 지난 복용 기록까지 없어지면 안 된다.
-- CASCADE 는 그대로 둔다 — 회원 탈퇴로 users 행이 지워질 때는 여전히 전부 지워지는 게 맞다.
ALTER TABLE medications ADD COLUMN deleted_at TIMESTAMPTZ;

-- 약 목록 조회는 거의 항상 "안 지운 것"만 본다
CREATE INDEX idx_medications_user_active
    ON medications (user_id) WHERE deleted_at IS NULL;
