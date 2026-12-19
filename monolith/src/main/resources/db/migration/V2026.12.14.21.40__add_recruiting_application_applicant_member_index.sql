-- 지원자 화면은 회원 ID로 지원서를 찾는다(내 지원서 목록, 같은 기수 지원서 확인).
-- 기존 유니크 제약은 (recruiting_round_id, applicant_member_id) 순서라 회원 ID만으로는 쓰지 못한다.
-- 같은 기수 확인은 "회원 ID 또는 이메일"로 찾는다. 이메일 쪽은 지금 uk_recruiting_application_email_key(applicant_email, application_key)를 탄다.
-- 익명 컬럼을 지우는 축소 배포에서 그 제약이 사라지면 이메일 인덱스를 따로 만들어야 한다.
CREATE INDEX IF NOT EXISTS ix_recruiting_application_applicant_member
    ON public.recruiting_application (applicant_member_id);
