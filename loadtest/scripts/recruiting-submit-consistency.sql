-- 리크루팅 제출 부하 테스트(k6 spike/recruiting-submit) 뒤 정합성 확인. 읽기만 한다.
--
-- 사용법 (run-recruiting-submit.sh가 부른다):
--   psql "$DATABASE_URL" -v round_id=<noticeId> -v grace_seconds=30 \
--     -f <실행 폴더>/first-requests.sql -f loadtest/scripts/recruiting-submit-consistency.sql
-- first-requests.sql은 k6 요청 기록에서 회원별 첫 요청 출발 시각을 k6_first_request 임시 테이블로 넣는다.
-- 그 파일 없이 돌리면 누락 판정(1번)만 "k6 기록 없음"으로 0건이 되고 나머지는 그대로 본다.
--
-- 합격 기준(expected = 0인 줄): 1 누락, 3 중복, 4 회원당 form 응답 여러 개, 5 답 없는 지원서,
-- 6 남은 작성 중 지원서, 7 지원서 없는 form 응답(롤백 누수), 8 마감+유예 뒤 제출.

\set ON_ERROR_STOP on
SET client_min_messages = warning;
\if :{?grace_seconds}
\else
  \set grace_seconds 30
\endif

CREATE TEMP TABLE IF NOT EXISTS k6_first_request (
    member_id BIGINT PRIMARY KEY,
    first_sent_at TIMESTAMPTZ NOT NULL,
    got_201 BOOLEAN NOT NULL
);

CREATE TEMP TABLE rs_target AS
SELECT r.id AS round_id,
       f.form_id,
       r.document_end_at AS deadline,
       r.document_end_at + make_interval(secs => :grace_seconds) AS grace_end
FROM recruiting_round r
JOIN recruiting_application_form f ON f.recruiting_round_id = r.id
WHERE r.id = :round_id;

\echo '== 대상 공고'
SELECT round_id, form_id, deadline, grace_end FROM rs_target;

CREATE TEMP TABLE rs_app AS
SELECT a.*
FROM recruiting_application a
JOIN rs_target t ON t.round_id = a.recruiting_round_id;

\echo '== 판정 (expected 0인 줄이 0이 아니면 실패)'
WITH t AS (SELECT * FROM rs_target),
expected AS (
    SELECT k.* FROM k6_first_request k, t WHERE k.first_sent_at < t.grace_end
),
missing AS (
    SELECT e.member_id, e.first_sent_at
    FROM expected e
    WHERE NOT EXISTS (
        SELECT 1 FROM rs_app a WHERE a.applicant_member_id = e.member_id AND a.status = 'SUBMITTED'
    )
)
SELECT check_no, check_name, actual, expected,
       CASE WHEN expected IS NULL THEN '-' WHEN actual = expected THEN 'PASS' ELSE 'FAIL' END AS result
FROM (
    SELECT 0 AS check_no, '마감+유예 전에 첫 요청을 보낸 회원 (k6 기록)' AS check_name,
           (SELECT count(*) FROM expected) AS actual, NULL::bigint AS expected
    UNION ALL
    SELECT 1, '1 누락: 그중 SUBMITTED 지원서가 없는 회원', (SELECT count(*) FROM missing), 0
    UNION ALL
    SELECT 1, '1a 누락 중 마감 전에 출발', (SELECT count(*) FROM missing m, t WHERE m.first_sent_at < t.deadline), NULL
    UNION ALL
    SELECT 1, '1b 누락 중 마감~마감+유예 사이 출발',
           (SELECT count(*) FROM missing m, t WHERE m.first_sent_at >= t.deadline), NULL
    UNION ALL
    SELECT 2, '2 SUBMITTED 지원서 수', (SELECT count(*) FROM rs_app WHERE status = 'SUBMITTED'), NULL
    UNION ALL
    SELECT 2, '2a k6가 201을 못 받았는데 저장된 회원(짧은 타임아웃 등)',
           (SELECT count(*) FROM k6_first_request k
            WHERE NOT k.got_201
              AND EXISTS (SELECT 1 FROM rs_app a WHERE a.applicant_member_id = k.member_id AND a.status = 'SUBMITTED')),
           NULL
    UNION ALL
    SELECT 3, '3 중복: (회차, 회원)에 지원서 2건 이상',
           (SELECT count(*) FROM (SELECT applicant_member_id FROM rs_app
                                  GROUP BY applicant_member_id HAVING count(*) > 1) d), 0
    UNION ALL
    SELECT 4, '4 이 양식에 form 응답이 2개 이상인 회원',
           (SELECT count(*) FROM (SELECT fr.respondent_member_id FROM form_response fr, t
                                  WHERE fr.form_id = t.form_id
                                  GROUP BY fr.respondent_member_id HAVING count(*) > 1) d), 0
    UNION ALL
    SELECT 5, '5 답이 하나도 없는 지원서',
           (SELECT count(*) FROM rs_app a
            WHERE NOT EXISTS (SELECT 1 FROM answer an WHERE an.form_response_id = a.form_response_id)), 0
    UNION ALL
    SELECT 6, '6 남은 작성 중(DRAFT) 지원서', (SELECT count(*) FROM rs_app WHERE status = 'DRAFT'), 0
    UNION ALL
    SELECT 7, '7 지원서가 가리키지 않는 form 응답(롤백 누수)',
           (SELECT count(*) FROM form_response fr, t
            WHERE fr.form_id = t.form_id
              AND NOT EXISTS (SELECT 1 FROM recruiting_application a WHERE a.form_response_id = fr.id)), 0
    UNION ALL
    SELECT 8, '8 submitted_at이 마감+유예 이후인 지원서',
           (SELECT count(*) FROM rs_app a, t WHERE a.submitted_at >= t.grace_end), 0
    UNION ALL
    SELECT 8, '8a submitted_at이 마감 이후인 지원서', (SELECT count(*) FROM rs_app a, t WHERE a.submitted_at >= t.deadline),
           NULL
) checks
ORDER BY check_no, check_name;

\echo '== 지원서 상태별 수'
SELECT status, count(*) FROM rs_app GROUP BY status ORDER BY status;

\echo '== 제출 시각 분포 (마감 기준 초)'
SELECT floor(extract(epoch FROM (a.submitted_at - t.deadline)) / 10) * 10 AS seconds_from_deadline_bucket,
       count(*)
FROM rs_app a, rs_target t
WHERE a.submitted_at IS NOT NULL
GROUP BY 1
ORDER BY 1;

\echo '== 누락 회원 (최대 20명)'
SELECT k.member_id, k.first_sent_at, k.first_sent_at - t.deadline AS from_deadline
FROM k6_first_request k, rs_target t
WHERE k.first_sent_at < t.grace_end
  AND NOT EXISTS (SELECT 1 FROM rs_app a WHERE a.applicant_member_id = k.member_id AND a.status = 'SUBMITTED')
ORDER BY k.first_sent_at
LIMIT 20;
