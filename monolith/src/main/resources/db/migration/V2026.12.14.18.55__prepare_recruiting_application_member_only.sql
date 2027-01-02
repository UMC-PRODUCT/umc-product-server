-- 리크루팅 지원서를 로그인 회원 전용으로 바꾸는 두 배포 중 첫 번째다.
-- 익명 지원과 v1 작성 중 지원서 이어 쓰기가 없어졌다. 이전 이미지도 이 스키마에서 그대로 뜬다.
-- 익명 지원 컬럼과 제약 삭제, applicant_member_id NOT NULL은 다음 배포의 별도 migration이 맡는다.
--
-- 1) 제출하지 않은 작성 중(DRAFT) 지원서와 그 form 응답·답변을 지운다.
--    남아 있으면 같은 회차 V2 제출이 막힌다. (회차, 회원) 유일 제약에 걸리고,
--    form이 회원당 응답 하나만 허용하면 form 응답 초안 때문에 FORM_RESPONSE_ALREADY_EXISTS로도 실패한다.
--    작성 중 지원서에는 평가·면접·판정 이력이 없다. 있으면 FK 오류로 배포가 멈춘다.
-- 2) application_key의 NOT NULL을 푼다. 새 이미지는 지원 키를 쓰지 않는다.
--    형식 CHECK와 (이메일, 지원 키) 유일 제약은 NULL을 통과시키므로 그대로 둔다.

CREATE TEMPORARY TABLE recruiting_draft_form_response ON COMMIT DROP AS
SELECT form_response_id AS id
FROM public.recruiting_application
WHERE status = 'DRAFT';

DELETE FROM public.recruiting_application
WHERE status = 'DRAFT';

DELETE FROM public.answer_choice
WHERE answer_id IN (
    SELECT a.id
    FROM public.answer a
    WHERE a.form_response_id IN (SELECT id FROM recruiting_draft_form_response)
);

DELETE FROM public.answer
WHERE form_response_id IN (SELECT id FROM recruiting_draft_form_response);

DELETE FROM public.form_response
WHERE id IN (SELECT id FROM recruiting_draft_form_response);

ALTER TABLE public.recruiting_application
    ALTER COLUMN application_key DROP NOT NULL;
