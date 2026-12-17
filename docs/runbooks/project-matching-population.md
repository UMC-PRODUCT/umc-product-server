# 중앙 확정 매칭 참여 인원 등록

TO 수정 기준은 `project_matching_population`이다. 가입·코드 입력·매칭 지부 이동으로 이 값을 갱신하지 않는다.
기수별 중앙 확정 자료를 받은 뒤 BE가 지부별 PM·Design·Web PE·Mobile PE 네 행을 등록한다. 참여자가 없는 파트도 0명으로 등록한다.
기획 챌린저가 매칭 지부를 옮겨 PM을 맡으면 그 프로젝트는 옮긴 지부의 PM 정원에 들어간다. 중앙 자료가 학교 기준이면 옮긴 지부 PM 값을 1 올리고 원지부 값을 1 내린다.
자료가 없는 값을 가입 인원으로 대신 채우지 않는다. 미등록 지부의 TO 저장은 `PROJECT-0256`, 합계 초과는 `PROJECT-0257`이다.

## 등록과 변경

아래 SQL의 바인딩 값은 중앙 자료와 대조해서 넣는다. `chapter.gisu_id`가 대상 기수와 일치해야 한다.
동일 기수의 TO 저장·합격 처리와 겹치지 않도록 같은 트랜잭션 잠금을 잡는다.

```sql
BEGIN;
SELECT pg_advisory_xact_lock(hashtextextended('project-matching:' || CAST(:gisuId AS text), 0));

INSERT INTO project_matching_population (gisu_id, chapter_id, part, participant_count)
SELECT :gisuId, c.id, :part, :participantCount
FROM chapter c
WHERE c.id = :chapterId AND c.gisu_id = :gisuId
ON CONFLICT (gisu_id, chapter_id, part)
DO UPDATE SET participant_count = EXCLUDED.participant_count, updated_at = now();

-- 네 파트를 등록한 뒤 합계 상한을 넘는 행이 없는지 확인한다.
SELECT population.part, population.participant_count, COALESCE(sum(quota.quota), 0) AS allocated
FROM project_matching_population population
LEFT JOIN project p ON p.gisu_id = population.gisu_id AND p.chapter_id = population.chapter_id
    AND p.status = 'IN_PROGRESS'
LEFT JOIN project_part_quota quota ON quota.project_id = p.id AND quota.part = population.part
WHERE population.gisu_id = :gisuId AND population.chapter_id = :chapterId
GROUP BY population.part, population.participant_count;

-- 결과를 확인한 뒤 COMMIT한다. 잘못된 값이면 ROLLBACK한다.
```

PM 정원 행이 없는 기존 프로젝트는 대표·보조 PM 인원을 기본 TO로 계산한다. 위 SQL은 명시적으로 저장된 정원만 집계하므로,
마지막 검증은 TO 관리 GET 응답의 `summary`와 `totals`로 확인한다.
확정 인원을 낮출 때 현재 배정 TO 합계보다 작아지면 먼저 프로젝트 TO를 조정한다.

## 적용 범위

- 수정 권한: 최고관리자는 전체 기수·전 지부, 총괄·부총괄은 소속 기수·전 지부, 지부장은 소속 기수·소속 지부. 중앙 일반 운영진은 소속 기수 조회만 가능하다.
- 최초 배정, 파트별 일반 차수의 지원 마감 후부터 결정 마감까지, 랜덤 매칭 시작부터 종료 전까지 수정 가능하다.
- 지원 마감 정각은 아직 지원 기간이다. 일반 차수 결정 마감 정각은 포함하고, 랜덤 종료 정각은 제외한다.
- 차수 사이 공백과 최종 종료 후에는 수정할 수 없다. 기존 `open-until` 설정은 기간 제한을 우회하지 않는다.
- 지부·파트별 전체 TO 합계는 승인완료 프로젝트 기준이다. 일괄 변경을 모두 적용한 뒤 상한을 검사한다.
- 최소 TO는 매칭·발표 대기 인원과 자동 선발 전 합격 인원을 사람 ID 기준으로 합친 값이다. 유효한 해제 예약은 기존 정책대로 제외한다.
- 기존 지원서와 매칭 확정 처리는 유지한다. 프로젝트 공개 시에도 상한을 검증한다.

실제 확정 데이터는 코드에 포함하지 않는다. 배포 후 해당 기수 데이터를 등록해야 TO 저장을 사용할 수 있다.
롤백 시 추가 테이블은 남겨 두며 기존 컬럼은 변경하지 않는다.
