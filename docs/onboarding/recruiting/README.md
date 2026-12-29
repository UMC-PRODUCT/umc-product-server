# Recruiting 온보딩

## 책임과 경계

Recruiting은 학교별 모집 Season, Round, 지원서, 평가, 면접 일정, 최종 등록 준비를 소유한다.

- Form은 section/question/option, 조건부 이동, 익명 FormResponse와 답변을 소유한다.
- Recruiting은 Form 관련 ID만 저장하고 공개 UseCase로 연동한다.
- Organization의 학교와 지부는 ID로 조회한다. 지부 변경을 반영하기 위해 `chapterId`는 반정규화하지 않는다.
- Authorization은 실제 Season/Round/Application 소속에 따라 권한을 판정한다.
- Challenger 등록은 공개 `addTrack(memberId, gisuId, track)` UseCase로 위임한다.
- Recruiting 내부 자식만 부모를 `LAZY @ManyToOne`으로 참조하며 역방향 `@OneToMany`는 사용하지 않는다.

관계와 흐름은 [다이어그램](../domain/recruiting-diagrams.md), 검증 범위는 [테스트 카탈로그](test-cases.md)를 참고한다.

## 엔티티 제한

| 엔티티 | 적용 제한 |
|---|---|
| `RecruitingSeason` | `(gisuId, schoolId)` 유일. 상태는 없으며 Season 공용 `memo`를 가진다. |
| `RecruitingSeasonTrackQuota` | `(season, track)` 유일, `targetCount >= 0`. Recruiting 지원 트랙만 허용하고 `INFRA_PLUS`는 금지한다. Round가 사용하는 트랙을 제거할 수 없고 `READY + REGISTERED`보다 TO를 낮출 수 없다. |
| `RecruitingRound` | `title`은 trim 후 1~100자이며 Season 안에서 대소문자 무시 유일. 본모집은 Season당 하나이고 `roundNo=1`. 추가모집은 최대 차수의 다음 번호만 허용한다. |
| `RecruitingRound` 일정 | 시간은 `Instant`. 접수 시작 < 접수 종료 <= 서류 발표 <= 면접 시작 < 면접 종료 <= 최종 발표 순서다. 면접 미진행 시 면접 기간과 `availabilityFormId`는 null이다. |
| `RecruitingRound` 트랙 | Round 트랙은 양수 TO를 가진 Season 트랙의 부분집합이며 중복과 `INFRA_PLUS`를 허용하지 않는다. 2지망 허용 여부를 소유한다. |
| `RecruitingApplicationForm` | Round당 최대 하나. Round 제목을 Form 제목으로 사용한다. 구조는 Round가 DRAFT일 때만 Upsert할 수 있다. |
| 실제 `Form` 생명주기 | Round와 함께 `DRAFT -> PUBLISHED -> CLOSED`로 전환한다. 지원서와 FormResponse가 모두 없으면 `OPEN -> DRAFT` 게시 취소가 가능하다. CLOSED Form은 응답 생성·수정·제출과 개별 답변 변경을 거부한다. 면접 일정 Form은 이 생명주기에 포함하지 않는다. |
| `RecruitingFormSectionPolicy` | `formSectionId`당 하나. `COMMON`은 track이 null, `TRACK`은 Round 모집 트랙이어야 한다. TRACK section의 조건부 이동은 COMMON 또는 같은 TRACK만 허용한다. |
| `RecruitingApplication` | 지원자는 로그인 회원뿐이라 엔티티에서 `applicantMemberId`가 필수다. Round별 같은 회원 지원은 한 건만 허용한다(`uk_recruiting_application_round_member`). email은 trim/lowercase해 저장한다. 테이블의 익명 지원 컬럼(`form_response_access_key`, `privacy_term_id`, `privacy_agreed_at`, `application_key`)과 그 제약은 이전 이미지가 뜨도록 남겨 두었고, 다음 배포의 migration에서 지운다. |
| `RecruitingApplication` 선택 | 1지망은 필수. 2지망은 Round가 허용할 때만 가능하고 1지망과 달라야 한다. `acceptedTrack`은 최종 합격 시 1·2지망 중 하나다. |
| `RecruitingRoundEvaluator` | `(round, memberId)` 유일. 등록 시 DOCUMENT와 INTERVIEW 평가 및 관련 조회가 모두 가능하지만 합불 판정 권한은 없다. |
| `RecruitingRoundInterviewQuestion` | content 비공백, `orderNo >= 0`, active. 생성자와 최종 변경자 member ID를 저장한다. 최초 면접 평가 후에는 비활성화만 가능하다. |
| `RecruitingApplicationInterviewQuestion` | Application별 개별 질문. content 비공백, `orderNo >= 0`, active. 최초 면접 평가 후 변경을 제한한다. |
| `RecruitingApplicationEvaluation` | `(application, evaluator, stage)` 유일. `DOCUMENT` 또는 `INTERVIEW`, `APPROVED` 또는 `REJECTED`. 최종 판정 전까지 본인 row를 Upsert할 수 있다. |
| `RecruitingInterviewSchedule` | Application당 하나. `AVAILABILITY_REQUESTED`, `AVAILABILITY_SUBMITTED`, `CONFIRMED`, `CANCELLED`. 확정 시 면접 기간 안의 시작/종료와 장소가 필요하다. 연락처는 snapshot으로 보존한다. |
| `RecruitingInterviewSession` | Round에 속한 운영 면접 세션. 세션 시작·종료는 Round 면접 기간 안에 있고 15분 경계에 정렬한다. 지원자 1명당 면접 시간은 15분의 양의 배수로 설정하며, 확정 일정이 참조 중인 세션은 수정·삭제할 수 없다. |

## Round 생성 규칙

- `REGULAR`: 입력 차수는 생략하거나 1이어야 하며 이미 본모집이 있으면 `409`다.
- `ADDITIONAL`: 기존 추가모집 최대 차수 + 1을 사용한다. 입력을 생략하면 자동 계산하고, 입력값이 예상 차수와 다르면 `409`다.
- 생성 시 Season row를 pessimistic lock으로 조회하므로 동시 요청에서도 같은 차수나 제목이 중복되지 않는다.
- 제목 중복은 서비스 검증과 `LOWER(title)` DB unique index가 함께 막는다.
- HTTP에서 존재하지 않는 자원은 `404`, 순서·중복·삭제 가능 상태 충돌은 `409`로 응답한다.

## 조회 모델

`RECRUITING-ADMIN-011` 관리자 Round 목록은 `gisuId`를 필수로 받고 `chapterId`, `schoolId`, `seasonId`, `track`, `sort`를 선택적으로 받는다. DRAFT를 포함한 관리 설정을 Season 단위로 묶으며 학교의 현재 지부 정보를 조회 시점에 결합한다.

`RECRUITING-ADMIN-081`은 모집 목록이 아니라 운영 현황 집계다. `gisuId` 내에서 `schoolIds`, `roundIds`, `schoolName`으로 범위를 좁히며 전체 합계와 학교별·Round별 상태 합계를 함께 반환한다. 조건에 포함된 학교나 Round에 지원서가 없어도 0건 그룹을 반환한다.

`RECRUITING-ADMIN-091` 평가 이력 목록과 `RECRUITING-ADMIN-092` CSV는 `chapterIds`와 `schoolIds`를 반복 쿼리 파라미터로 받는다(예: `chapterIds=1&chapterIds=2`). 각 목록 내부는 OR, 지부·학교 목록을 함께 주면 AND로 기수 내 학교 범위를 정한다. `[]` 접미사 키는 사용하지 않는다.

### Round와 Form 상태

| 요청 | 허용 조건 | 결과 |
|---|---|---|
| `DRAFT -> OPEN` | 지원 Form 구조가 유효할 것. 면접 Round는 availability Form이 없으면 서버가 자동 생성·게시한 뒤 검증한다 | Round OPEN, RecruitingApplicationForm/실제 Form PUBLISHED, 면접 Round면 availability 매핑 확정 |
| `OPEN -> DRAFT` | RecruitingApplication과 실제 FormResponse가 모두 0건 | Round/RecruitingApplicationForm/실제 Form DRAFT |
| `OPEN -> CLOSED` | OPEN 상태 | Round/RecruitingApplicationForm/실제 Form CLOSED |
| `CLOSED -> DRAFT/OPEN` | 허용하지 않음 | `409` |

## Form 구조 관리

`RECRUITING-ADMIN-021`은 기존 Form ID 연결 API가 아니라 Form 전체 구조 Upsert다.

1. Round가 DRAFT인지 확인한다.
2. 요청의 section client key 중복과 모든 기존 section/question/option ID의 Form 소속을 검증한다.
3. section, question, option을 diff 기반으로 생성·수정·삭제한다.
4. 임시 `nextSectionKey`를 실제 section ID로 변환한다.
5. COMMON/TRACK 정책을 같은 요청에서 동기화한다.
6. Round OPEN 시 모든 section 정책과 모집 트랙별 TRACK section을 검증하고 Form을 게시한다.

별도 Form 게시·마감 및 section 정책 추가 API는 제공하지 않는다. Form 자체 접수 기간 동기화는 공개 UseCase가 제공될 때 연결할 TODO로 남아 있다.

## 면접 일정 조율 Form

`availabilityFormId`/`availabilityScheduleQuestionId`는 지원 Form이 아니라 비익명·SCHEDULE 필수 질문 하나짜리 전용 Form을 가리키며,
매핑이 비어 있으면 Round OPEN 시 `RecruitingInterviewAvailabilityFormProvisioner`가 생성·게시한다.
Round 수정 요청에 매핑이 없으면 기존 값을 승계한다. configuration을 통째로 교체하는 구조라 승계하지 않으면 매핑이 사라진다.
OPEN Round에서 면접을 껐다 다시 켜면 승계할 값이 없으므로 수정 시점에 새로 생성한다.

## 지원과 한 기수 한 번 지원

- 지원자는 로그인 회원만이고 V2 지원하기 API로 한 번에 제출한다([V2 지원하기](#v2-지원하기)). 공고 목록·본문·양식은 V2 공고 API로 조회한다.
- 같은 Round의 중복 지원은 상태와 무관하게 금지한다.
- 한 기수에는 한 번만 지원한다. 같은 기수의 어느 학교·회차(추가모집 포함)에든 제출한 지원서가 있으면 결과(진행 중·불합격·합격)와 상관없이 다른 회차에 지원할 수 없다.
- 작성 중(`DRAFT`)·철회(`CANCELLED`) 지원서는 막지 않는다. V2에는 둘을 만드는 경로가 없고, 철회는 v1 시절 데이터뿐이다.

## 평가와 판정

Round evaluator는 지원서 목록, 상세와 Form 답변을 조회하고 서류·면접 평가를 Upsert한다. evaluator가 자신의 평가를 제출하기 전에는 타 evaluator 평가를 볼 수 없고, 제출 후 같은 stage 평가를 볼 수 있다. Season 관리자는 제출 여부와 관계없이 전체 평가를 조회한다.

평가와 실제 판정은 분리한다.

- 평가: evaluator가 `APPROVED` 또는 `REJECTED` 의견과 최대 2000자 comment를 저장한다.
- 서류 판정: 학교 회장단 또는 중앙 총괄단 이상이 수행한다.
- 최종 판정: 같은 관리 권한이 수행하며 합격 시 지원 지망 중 `acceptedTrack`을 선택한다.
- 등록: 중앙 총괄단 이상만 `NOT_READY -> READY -> REGISTERED`를 수행한다.

서류 합격 시 면접 Round는 `INTERVIEW_ASSIGNED`와 일정 row/Outbox를 같은 transaction에 저장한다. 면접 미진행 Round는 바로 `INTERVIEW_SKIPPED`가 된다. 운영진이 면접을 생략하면 이미 생성된 일정은 `CANCELLED`로 보존한다.

## REST API

`admin`은 역할 이름이 아니라 Recruiting 관리 surface를 나타낸다. 실제 허용 역할은 각 UseCase가 자원 소속과 함께 판정한다.

Swagger `operationId`는 suffix 없이 숫자 3자리를 사용한다. 관리자 API는 Season `001~004`, Round `011~017`,
Form `021`, evaluator `031~033`, 질문 `041~048`, 일정 `051~052`, 판정 `061~063`, 등록 `071~073`,
통계 `081~082`, 히스토리 `091~092` 대역으로 구분한다.

### 지원자 면접과 평가

v1 지원자 API(공개 모집 목록·양식 구조, 회원·익명 지원서 작성·수정·제출·철회·조회)는 없앴다. 지원자 쪽은 V2 API를 쓴다. 아래 면접 가능 시간 제출·면접 일정 조회는 v1 그대로 남는다.

| Method | URI | 역할 |
|---|---|---|
| PUT | `/api/v1/recruiting/applications/{applicationId}/interview-schedule/availability` | 로그인한 면접 대상 지원자가 본인의 면접 가능 시간 제출 (`SCHEDULE-001`) |
| GET | `/api/v1/recruiting/rounds/{roundId}/applications` | evaluator/운영진용 지원서 페이지 조회 |
| GET | `/api/v1/recruiting/rounds/{roundId}/applications/{applicationId}` | evaluator/운영진용 지원서 답변 상세 조회 |
| PUT | `/api/v1/recruiting/rounds/{roundId}/applications/{applicationId}/evaluations/{stage}` | 본인 평가 Upsert |
| GET | `/api/v1/recruiting/rounds/{roundId}/applications/{applicationId}/evaluations/{stage}` | 공개 정책을 적용한 stage 평가 조회 |
| GET | `/api/v1/recruiting/applications/{applicationId}/interview-schedule` | 본인 면접 일정 조회 |

### 관리 surface

| Method | URI | 역할 |
|---|---|---|
| GET | `/api/v1/recruiting/admin/rounds` | 내부 설정과 모든 상태를 포함한 운영진용 Season별 Round 조회 (`ADMIN-011`) |
| GET | `/api/v1/recruiting/admin/seasons/{seasonId}` | Season memo, TO와 Round 설정 조회 |
| GET | `/api/v1/recruiting/admin/seasons/{seasonId}/rounds/title-availability` | 제목 중복 확인 |
| POST | `/api/v1/recruiting/admin/seasons` | Season과 초기 TO 생성 |
| PATCH | `/api/v1/recruiting/admin/seasons/{seasonId}` | Season 공용 memo 수정 |
| PUT | `/api/v1/recruiting/admin/seasons/{seasonId}/quotas` | 트랙별 TO 전체 교체와 소속 지부 전체 TO 저장. 지부 전체 TO는 같은 기수·지부의 학교별 파트 TO 합계와 일치해야 한다. |
| POST | `/api/v1/recruiting/admin/seasons/{seasonId}/rounds` | Round 생성 |
| PUT | `/api/v1/recruiting/admin/seasons/{seasonId}/rounds/{roundId}` | Round 설정 수정 |
| PATCH | `/api/v1/recruiting/admin/seasons/{seasonId}/rounds/{roundId}/status` | Round/Form OPEN·CLOSED 동기화와 데이터 없는 OPEN의 DRAFT 게시 취소 |
| POST | `/api/v1/recruiting/admin/seasons/{seasonId}/rounds/{roundId}/clone` | 다른 Season으로 Round 구조 복제 |
| DELETE | `/api/v1/recruiting/admin/seasons/{seasonId}/rounds/{roundId}` | 지원서·Form 응답 없는 DRAFT Round hard delete |
| PUT | `/api/v1/recruiting/admin/seasons/{seasonId}/rounds/{roundId}/form` | Form 전체 구조와 section 정책 Upsert |
| POST/DELETE/GET | `/api/v1/recruiting/admin/rounds/{roundId}/evaluators/{memberId?}` | Round evaluator 관리 |
| POST/PUT/DELETE/GET | `/api/v1/recruiting/admin/rounds/{roundId}/questions/{questionId?}` | 공통 면접 질문 관리 |
| POST/PUT/DELETE/GET | `/api/v1/recruiting/admin/applications/{applicationId}/questions/{questionId?}` | 개별 면접 질문 관리 |
| GET | `/api/v1/recruiting/admin/rounds/{roundId}/interview-sessions` | Round 면접 세션 목록 조회 |
| POST | `/api/v1/recruiting/admin/rounds/{roundId}/interview-sessions` | Round 면접 세션 생성(지원자 1명당 면접 시간을 15분 배수로 설정) |
| PUT/DELETE | `/api/v1/recruiting/admin/rounds/{roundId}/interview-sessions/{sessionId}` | 확정 배정이 없는 세션 수정/삭제 |
| GET | `/api/v1/recruiting/admin/rounds/{roundId}/interview-schedule-board?date=YYYY-MM-DD` | KST 날짜의 계산 슬롯·대기/확정 지원자 보드 조회 |
| POST | `/api/v1/recruiting/admin/rounds/{roundId}/interview-schedule/confirmations` | 세션 슬롯 기준 일정 일괄 확정(한 transaction에서 원자 처리) |
| PATCH | `/api/v1/recruiting/admin/applications/{applicationId}/document-decision` | 서류 최종 판정 |
| POST | `/api/v1/recruiting/admin/applications/{applicationId}/interview/skip` | 면접 생략 및 일정 취소 |
| PATCH | `/api/v1/recruiting/admin/applications/{applicationId}/final-decision` | 최종 판정과 acceptedTrack 결정 |
| POST | `/api/v1/recruiting/admin/applications/{applicationId}/interview-schedule/request` | 자동 요청 실패 시 멱등 재시도 |
| PUT | `/api/v1/recruiting/admin/applications/{applicationId}/interview-schedule/confirmation` | `sessionId`를 받는 단건 facade. 선택 슬롯은 세션에서 계산하고, 현재 요청의 `startsAt`·`contactSnapshot`을 전달한다. |
| POST/DELETE | `/api/v1/recruiting/admin/applications/{applicationId}/registration/ready` | TO 예약/반환 |
| POST | `/api/v1/recruiting/admin/applications/{applicationId}/registration/registered` | Challenger 등록 확정 |
| GET | `/api/v1/recruiting/admin/summary` | 복수 학교·Round 및 학교명 조건의 상태 집계 (`ADMIN-081`) |
| GET | `/api/v1/recruiting/admin/statistics.csv` | 민감정보를 제외한 CSV 다운로드 |
| GET | `/api/v1/recruiting/admin/decision-histories` | 중앙 전용 서류/최종 판정 이력 감사 조회 (`ADMIN-091`) |
| GET | `/api/v1/recruiting/admin/decision-histories.csv` | 판정 이력 CSV 다운로드, 원문 email·실명 제외 (`ADMIN-092`) |

### V2 구현 기준

V2 REST 경로는 `/api/v2/recruiting`에서 시작한다. 관리자 API는 `/api/v2/recruiting/admin` 아래에 둔다.

| 위치 | 책임 |
|---|---|
| `adapter/in/web/v2`와 `dto/request`, `dto/response` | HTTP 요청 검증, 로그인 회원 ID 추출, UseCase 호출, 응답 변환 |
| `application/port/in/query`와 `application/service/query` | 조회 계약, 자원 범위와 권한 확인, 읽기 전용 트랜잭션 |
| `application/port/in/command`와 `application/service/command` | 생성·수정·삭제 계약, 변경 권한과 도메인 규칙 검증, 쓰기 트랜잭션 |

V2 REST 코드와 API 통합 테스트는 `web/v2`에 둔다. 리크루팅 V2 전용 타입은 `V2Controller`, `V2Request`, `V2Response`, `V2UseCase`, `V2Info`, `V2QueryService`처럼 이름에 버전을 표시한다.

| 식별자 | 기준 |
|---|---|
| `gisuId` | Organization 기수의 ID. 화면에 표시하는 기수 번호는 `generation`이다. |
| `chapterId` | Organization 지부의 ID. 지부의 기수는 `GetChapterUseCase.getGisuIdByChapterId`로 확인한다. |
| `schoolId` | Organization 학교의 ID. 기수별 학교의 지부는 `GetChapterUseCase.findByGisuAndSchool(gisuId, schoolId)`로 확인한다. |

관리자 권한은 자원에 연결된 기수를 기준으로 확인한다. 지부·학교 ID를 함께 받는 기능은 Organization 공개 조회 UseCase로 소속 관계를 확인한다. 지원자 본인의 지원 상태 조회와 초안 생성에는 로그인 회원 ID를 사용한다.

### V2 관리자 기수 조회

`RECRUITING-ADMIN-202` (`GET /api/v2/recruiting/admin/gisus`)는 선택한 직책이 조회할 수 있는 기수를 최신 기수부터 반환한다. 총괄·부총괄 직책으로 조회하거나 슈퍼 관리자 모드로 조회하면 전체 기수를 반환한다. 중앙 운영국원·교육국원, 지부장, 학교 운영진은 선택한 직책이 속한 기수만 조회한다.

`RECRUITING-ADMIN-206` (`GET /api/v2/recruiting/admin/gisus/creation-eligibility`)은 새 기수 화면 진입 전에 호출한다. 생성과 동일하게 선택 직책을 검증한다. 총괄·부총괄 또는 최고 관리자 모드에서는 최근 기수 활동 종료일 50일 전 한국 시간 자정을 `creatableAt`으로 반환하고 그 시각부터 `canCreate`가 true다. 첫 기수는 true와 null, 생성 권한이 없는 유효한 직책은 false와 null을 반환한다. 실제 생성 시 잠금 안에서 날짜를 다시 확인한다.

`RECRUITING-ADMIN-201` (`GET /api/v2/recruiting/admin/gisus/{gisuId}`)은 기수 ID·번호, 활동 시작·종료 시각, 활성 여부를 조회한다. 기수 정보는 Organization의 `GetGisuUseCase`에서 가져온다.

- 기수 목록·생성·상세·수정·삭제에서 운영진은 선택한 본인 직책의 `challengerRoleId` 쿼리 값을 보낸다. 총괄·부총괄 직책과 슈퍼 관리자 모드는 모든 기수의 상세를, 그 외 운영진은 선택한 직책이 속한 기수의 상세를 조회할 수 있다.
- 서버는 로그인 회원이 요청한 직책을 보유하는지 검증한다. 직책 ID를 생략한 경우 서버가 `SUPER_ADMIN` 권한을 확인한다. 일반 운영진의 ID 생략, 미존재 직책 ID, 타인 직책 ID는 `403 AUTHORIZATION-0002`를 반환한다.
- `challengerRoleId` 값이 `0`, 음수 또는 정수로 변환할 수 없는 형식이면 `400 COMMON-400`을 반환한다.
- 대상 기수 총괄단, 유효한 설정 초기화 담당자, `SUPER_ADMIN`은 공식 리크루팅 종료 전까지 기수와 파트를 편집할 수 있다. 삭제는 공식 리크루팅 시작 전까지만 가능하다. 상세의 `canEdit`, `canEditParts`, `canDelete`에 반영한다. 연결 데이터는 삭제 요청에서 별도로 검사한다.
- 생성과 수정에서 `recruitingStartAt`, `recruitingEndAt`을 ISO 8601 시각으로 입력한다. 상세와 조직 도메인의 `GetGisuUseCase`에서 조회한다. 최초 설정에는 두 값이 모두 필요하다. 시작보다 종료가 늦고 종료보다 활동 시작이 늦어야 한다. 한국 날짜 양끝을 포함해 최대 25일이다. 위반 시 `400 ORGANIZATION-0107`이다.
- 모집 시작 시각부터 `canEditRecruitingStart`가 false이며 시작일 변경은 `409 ORGANIZATION-0108`이다. 모집 시작 시각부터 삭제는 `409 ORGANIZATION-0111`, 모집 종료 시각부터 수정은 `409 ORGANIZATION-0109`이다.
- V2 생성에서는 공식 시작·종료 시각이 모두 필수다. 기수 번호가 가장 큰 기수의 활동 종료일 50일 전 한국 시간 00시부터 생성 가능하다. 그 전에는 `409 ORGANIZATION-0110`이다. 첫 기수는 제한이 없다. V1 생성·삭제에는 이 규칙을 적용하지 않는다. 공식 기간이 없는 기수는 활동 종료 시각부터 수정은 `409 ORGANIZATION-0109`, 삭제는 `409 ORGANIZATION-0106`이다. 그 전에는 활성 기수의 기본 정보만 잠긴다.
- 기수 ID가 양의 정수가 아니면 `400 COMMON-400`, 미로그인은 `401`, 권한 부족은 `403 AUTHORIZATION-0002`, 조회 권한을 통과했으나 기수가 없으면 `404 ORGANIZATION-0020`을 반환한다. 오류는 플랫폼 공통 응답 형식을 사용한다.

`RecruitingGisuV2Controller`가 `GetRecruitingGisuDetailV2UseCase`를 호출한다. `RecruitingGisuV2QueryService`는 조회 권한을 확인한 뒤 기수 정보를 가져오고, 역할에 따른 관리 권한을 계산한다. Swagger의 응답 스키마는 `RecruitingGisuDetailV2Response`다.

### V2 관리자 기수 생성

`RECRUITING-ADMIN-203` (`POST /api/v2/recruiting/admin/gisus`)은 기존 기수의 본인 총괄·부총괄 직책을 `challengerRoleId` 쿼리 값으로 전달해야 생성할 수 있다. 슈퍼 관리자 모드는 직책 ID를 생략한다. 총괄단 직책을 보유한 회원도 학교 회장 등 다른 직책으로 요청하면 `403 AUTHORIZATION-0002`를 반환한다.

생성 요청의 `parts`에 활동 파트 이름을 보내면 기수와 함께 저장한다. 이름의 앞뒤 공백을 제거한 뒤 빈 이름과 중복 이름은 `400 RECRUITING-0600`으로 거부한다. 기존 요청은 `parts`를 생략할 수 있다. 생성과 상세 조회의 `parts` 응답은 `partId`, `name`을 등록 순서대로 제공한다.

비활성 기수를 생성한 총괄·부총괄은 기존 총괄단 역할이 유효한 동안 그 기수의 리크루팅 설정을 초기화할 수 있다. 기수를 처음 활성화하면 초기화 권한이 종료된다. 초기 설정 변경은 기수 행을 잠근 뒤 권한을 다시 확인하며, 활성화가 먼저 완료되면 403을 반환한다.

### V2 관리자 활동 파트 추가·이름 수정·삭제

`RECRUITING-ADMIN-204` (`PATCH /api/v2/recruiting/admin/gisus/{gisuId}`)의 선택 필드 `parts`에 `[{"partId":34,"name":"Web PE"}]`를 보내면 해당 파트의 이름을 수정한다. `partId`가 없는 항목은 기존 목록 뒤에 요청 순서대로 추가한다. 기존 파트의 ID와 등록 순서가 유지되며, 보내지 않은 파트는 기존 이름을 유지한다. `parts` 생략이나 빈 배열은 추가·이름 변경을 하지 않는다.

기수 상세의 `canDeleteParts`가 true일 때만 `deletePartIds`에 삭제할 파트의 양의 정수 ID를 전달한다. 변경 전후 모두 삭제 가능한 상태여야 하므로 모집 기간 최초 설정과 파트 삭제를 한 번에 요청할 수 없다. 생략하거나 빈 배열이면 삭제하지 않는다. 삭제한 파트의 커리큘럼 초안과 게시본 및 예약도 함께 삭제된다. 공식 모집 시작 시각 미설정 또는 모집 진행 중 삭제는 `409 RECRUITING-0602`, 모집 종료 후 수정은 `409 ORGANIZATION-0109`다. 중복된 삭제 ID 또는 같은 파트의 수정·삭제 요청은 `400 RECRUITING-0603`이다. 요청 전체를 한 트랜잭션으로 처리한다.

대상 기수의 기존 수정 권한을 적용한다. 공식 기간이 없는 활성 기수는 추가와 이름 변경만 허용하며, 기수 번호 또는 기간을 함께 보내면 기존 오류인 `409 ORGANIZATION-0101`을 반환한다. 대상 기수에 없는 파트 ID는 `404 RECRUITING-0601`, 중복된 파트 ID나 공백·중복 이름은 `400 RECRUITING-0600`을 반환한다. 성공 응답 형식은 기존과 같으며 바뀐 이름은 기수 상세의 `parts`나 파트별 커리큘럼 조회에서 확인할 수 있다.

### V2 기수별 학교 설정

대상 기수 운영진은 참여 학교 목록과 상세를 읽을 수 있다. 중앙 운영진(총괄·부총괄·운영국원·교육국원)과 `SUPER_ADMIN`은 학교 등록·편집·참여 해제가 가능하다. 삭제되었거나 다른 기수에 속한 지부의 지부장 직책으로는 중앙 설정에 접근할 수 없다. 지부장은 대상 기수에서 담당 지부에 배정된 본인 학교만 편집하고, 학교 운영진은 해당 직책으로 담당하는 학교를 편집한다. 목록·상세의 `canEdit`, 학교 정보 수정과 기존 로고 준비·완료는 같은 편집 권한을 적용한다.

일반 운영진은 학교 API의 `challengerRoleId` 쿼리에 선택한 직책 ID를 전달한다. 슈퍼 관리자 모드는 이 값을 생략한다.

목록은 학교명·약칭 검색, `chapterId` 필터와 이름·지부·인원 정렬을 지원한다. `memberCount`는 대상 기수에서 활동 중이거나 수료한 학교 회원 수다. 학교 정보 수정은 대상 기수 참여에 적용된다. 기수가 삭제되면 그 기수의 학교 참여와 설정을 함께 정리한다. 신규 학교 등록에는 확인된 로고가 필요하며, 기존 학교 연결에는 `schoolId`만 전달한다.

신규 학교의 약칭은 50자, 비고·링크 제목·URL은 각각 255자까지 허용한다. 기수별 수정에는 기존 약칭 255자 제한을 유지하며 비고·링크에는 등록 길이 제한을 적용하지 않는다. 공백뿐인 학교명, 255자를 넘는 지부명, 학교 정보·링크·지부명·활동 파트 초안 제목에 포함된 NUL 문자는 400 COMMON-400으로 거절한다.

기존 학교의 로고 업로드 준비와 확인에는 `schoolId` 쿼리 값을 함께 전달한다. 신규 학교용 로고를 업로드할 때는 생략한다. 로고 준비 요청은 PNG·SVG와 최대 5 MiB를 지원한다. SVG는 응답의 업로드 헤더에 포함된 `Content-Disposition` 값을 그대로 전달한다. 학교 수정 요청의 `logoFileId`로 교체하고 `removeLogo: true`로 제거한다.

학교 목록의 각 항목과 상세·등록·수정 응답은 기수별 학교 참여의 `revision`(UUID)을 제공한다. 학교 정보를 수정할 때는 PATCH 본문에, 참여를 해제할 때는 DELETE 쿼리에 조회한 `revision`을 그대로 보낸다. 성공한 수정 응답의 새 값으로 화면의 버전을 갱신한다. 참여 해제 후 다시 등록하면 새 버전을 발급한다.

버전이 다르면 `409 ORGANIZATION-0112`를 반환하고 변경을 적용하지 않는다. 화면의 입력을 유지한 채 최신 정보를 다시 조회하고 사용자가 변경 내용을 확인하도록 안내한다. 빈 문자열·공백이나 UUID 형식에 맞지 않는 버전은 400으로 거절한다. 버전을 생략하면 기존 방식으로 처리하므로 동시 수정 보호를 받지 못한다. 이 경우에도 수정이 성공하면 버전이 바뀐다.

### V2 지원자 공고 조회

지원자 API는 로그인 회원의 학교(`Member.schoolId`)와 오늘 날짜의 기수(`GetGisuUseCase.findGisuByDate`)로 범위를 정한다. 학교가 없는 회원은 `400 MEMBER-0009`, 미로그인은 `401`이다. 공고 ID(`noticeId`)는 회차(Round) ID이고, 공고 제목은 회차 제목이다.

| operationId | API | 응답 |
|---|---|---|
| `RECRUITING-NOTICE-201` | `GET /api/v2/recruiting/notices/open` | 지금 서류를 접수하는 공고 하나. 여러 건이면 먼저 만든 공고(경고 로그). 없으면 `notice`가 `null`이다. |
| `RECRUITING-NOTICE-202` | `GET /api/v2/recruiting/notices/closed` | 마감된 공고 목록(`notices[]`). 정규 모집 → 추가 모집 1차 → 2차 순이고, 없으면 빈 배열이다. |
| `RECRUITING-NOTICE-203` | `GET /api/v2/recruiting/notices/{noticeId}` | 공고 본문(`RecruitingNoticeDetailV2Response`). 진행 중·마감 탭에 보이는 공고만 볼 수 있다. 진행 중 공고는 `/notices/open`이 보여주는 공고뿐이다. |
| `RECRUITING-NOTICE-205` | `GET /api/v2/recruiting/notices/public?status=OPEN\|CLOSED&page=` | 로그인 없이(`@Public`) 오늘 기수 전체 학교 공고 카드를 6개씩. 진행 중은 학교마다 `/open`과 같은 1건을 서류 마감 임박순, 마감은 최근 마감순. `page`·`totalPages`, 범위를 넘으면 가장 가까운 페이지 |

- 기수 사이 공백기에는 `generation`이 `null`이고 공고는 비어 있다.
- 비로그인 목록은 로그인 탭과 같은 판정 규칙을 쓴다. `RecruitingNoticeV2Finder`가 규칙(`openRoundsOf`·`closedRoundsOf`)을 조회와 나눠 두고, 기수 전체 공고를 한 번에 읽어(`listActiveByGisuId`) 시즌마다 같은 규칙을 적용한다. 한 학교에 진행 중 공고가 여러 건일 때의 경고 로그는 로그인 탭에서만 남긴다(비로그인 목록은 요청마다 모든 학교를 보므로). 공고 상세는 없다(시안에서 카드를 누르면 로그인 안내).
- 비로그인 목록의 쿼리는 학교·공고 수와 상관없이 기수 · 공고 · 학교 상세(학교 · 링크) 4개다. 그 페이지에 로고가 있으면 파일 1개가 더해진다. 페이지는 판정 규칙을 SQL로 옮기지 않으려고 메모리에서 자른다(한 기수 공고는 학교 수 × 회차 수).
- 마감은 `RecruitingRound.isClosedAt(now)`가 판정한다. 회차 상태가 `CLOSED`이거나 서류 접수 종료 시각이 지났으면 마감이다.
- 표시 순서는 `RecruitingRound.DISPLAY_ORDER`(정규 먼저 → 차수 번호 → ID)다.
- 초안(회차 `DRAFT`, 지원 양식이 없거나 `DRAFT`)은 목록과 본문에서 모두 제외한다.
- 본문은 다른 학교 공고, 지난 기수 공고, 기수 사이 공백기, 초안, 접수 시작 전 공고, 진행 중이지만 `/notices/open`이 고르지 않은 공고, 없는 공고에 모두 `404 RECRUITING-0002`를 반환한다. 존재 여부를 숨기려고 사유를 나누지 않는다.
- 목록 카드는 학교 이름·로고, 모집 파트, 서류 접수 기간을 보여 준다. 마감 공고가 한 건이면 화면이 본문 API를 바로 호출한다. 서버는 건수와 무관하게 목록만 준다.

`RecruitingNoticeV2Controller`가 `GetRecruitingNoticeV2UseCase`를 호출하고, `RecruitingNoticeV2QueryService`가 학교·기수 범위를 확인한다. 진행 중 공고 선택, 마감 목록, 공고가 탭에 보이는지는 `RecruitingNoticeV2Finder`가 판단하며 지원하기도 같은 Finder를 쓴다. 응답 스키마는 `RecruitingOpenNoticeV2Response`, `RecruitingClosedNoticesV2Response`, `RecruitingNoticeDetailV2Response`다.

### V2 지원하기

로그인 회원이 내 학교 공고에 지원서를 한 번에 제출한다. 임시저장·수정·철회와 익명 지원은 없다. 요청은 희망 파트(`firstChoice`) 하나와 답변만 받는다. 지원서 이름·이메일은 회원 이름(`Member.name`)·계정 이메일이고 2지망은 없다. 지원자 이름에는 공백을 쓸 수 없으므로 회원 이름의 공백 문자를 모두 지워 쓴다(`RecruitingApplicant.of`, `김 철수` → `김철수`). 양식의 이름 문항 답은 답변으로만 저장하고 회원 이름과 비교하지 않는다. 지원자에게 보이는 지원서 상태(`applicationState`)는 `NONE`·`SUBMITTED` 둘뿐이다(`RecruitingApplicationState.from`, 작성 중·철회는 `NONE`).

| operationId | API | 응답 |
|---|---|---|
| `RECRUITING-APPLICATION-201` | `GET /api/v2/recruiting/applications/eligibility?noticeId=` | `applicationState`, `canApply`, `applicationId`(제출했을 때만), `reasons[]`(지원할 수 없는 사유 전부), `serverTime` |
| `RECRUITING-NOTICE-204` | `GET /api/v2/recruiting/notices/{noticeId}/application-form` | 양식 섹션(COMMON·TRACK+파트, 모든 파트)·문항·선택지와 면접 가능 시간 칸(`interviewSlots`), `serverTime` |
| `RECRUITING-APPLICATION-206` | `POST /api/v2/recruiting/applications/portfolio-uploads` | 요청 `noticeId`, `fileName`, `contentType: application/pdf`, `fileSize`. `fileId`, `uploadUrl`, `uploadMethod`, `headers`, `expiresAt` |
| `RECRUITING-APPLICATION-207` | `PUT /api/v2/recruiting/applications/portfolio-uploads/{fileId}/confirmation` | `fileId` |
| `RECRUITING-APPLICATION-202` | `POST /api/v2/recruiting/applications` | 요청에 `clientRequestedAt`(선택). `201`, `applicationId`, `applicationState: SUBMITTED`, `appliedTrack` |

지원할 수 없는 사유는 `RecruitingApplicationEligibilityPolicy`가 아래 순서로 모두 모은다. 조회는 사유를 그대로 돌려주고, 제출은 첫 사유의 오류로 거절한다.

| 순서 | 사유 | 조건 | 제출 오류 |
|---|---|---|---|
| 1 | `NOT_MY_SCHOOL` | 공고 학교 ≠ 회원 학교 | `409 RECRUITING-0331` |
| 2 | `ALREADY_APPLIED` | 이 공고에 지원서가 있음(철회 포함) | `409 RECRUITING-0301` |
| 3 | `APPLICATION_CLOSED` | 회차 OPEN + 양식 PUBLISHED + 서류 접수 기간 안이 아님(제출은 종료 뒤 유예까지 접수 중) | `409 RECRUITING-0332` |
| 4 | `ACTIVE_IN_OTHER_SCHOOL` | 같은 기수 다른 학교(다른 회차)에 제출한 지원서 | `409 RECRUITING-0302` |
| 5 | `ACTIVE_IN_GISU` | 같은 기수 다른 회차에 제출한 지원서 | `409 RECRUITING-0303` |

- 이 공고(같은 회차)의 지원서는 `ALREADY_APPLIED`로만 세고 4·5번에서는 뺀다. 다른 학교 지원서는 `[ACTIVE_IN_OTHER_SCHOOL, ACTIVE_IN_GISU]`, 같은 학교 다른 회차 지원서는 `[ACTIVE_IN_GISU]`다.
- 제출했는지는 `RecruitingApplication.isSubmitted()`가 판단한다(`RecruitingApplicationState.from`과 같다). 발표 시각은 보지 않는다. 결과와 상관없이 막으므로 지원 가능 여부로 결과를 짐작할 수 없다.
- 같은 기수 중복은 DB 제약이 아니라 기수·회원 락과 이 판정으로 막는다. 지원서 테이블에 기수 컬럼이 없어서(회차 → 시즌 → 기수) 제약을 걸 수 없다.
- 같은 사람은 회원 ID 또는 정규화 이메일이 같은 지원서다(`listByGisuIdAndApplicant`).
- 공고는 `RecruitingNoticeV2Finder`로 찾으므로 탭에 보이지 않는 공고는 `404 RECRUITING-0002`다. 다른 학교 공고는 지원 가능 여부 조회·제출에서는 `NOT_MY_SCHOOL` 사유이고, 양식 조회에서는 공고 본문과 같이 `404`다(`RecruitingNoticeV2Finder.getVisibleNoticeOfSchool`). 양식 조회는 마감 공고에 `409 RECRUITING-0332`를 반환한다. 마감 판정은 정책과 같은 `RecruitingApplicationForm.isAcceptingAt`이다.
- `ALREADY_APPLIED`를 `APPLICATION_CLOSED`보다 앞에 둔다. 저장된 지원자가 응답을 못 받고 마감 뒤 다시 내면 "마감"이 아니라 "이미 지원"을 받아야 한다.
- 마감은 서버 도착 시각으로 판정한다. 컨트롤러가 트랜잭션 밖에서 도착 시각을 찍어 명령에 넣고(`arrivedAt`), 판정과 제출 시각(`submittedAt`)에 같은 값을 쓴다. 연결이나 락을 기다린 시간은 판정에 들어가지 않는다. `open-in-view`가 꺼져 있어 컨트롤러에서는 아직 DB 연결을 빌리지 않았다.
- 제출만 서류 접수 종료 뒤 유예(`app.recruiting.submission.closing-grace`, 기본 30초)까지 도착한 요청을 받는다. 화면 버튼은 종료 시각에 닫히고, 그 전에 누른 요청이 늦게 도착해도 받으려는 값이다. 지원 가능 여부 조회와 양식 조회에는 유예가 없다. 운영진이 회차를 CLOSED로 바꾸면 유예 없이 마감이다.
- 요청의 `clientRequestedAt`(지원자가 누른 시각, 응답의 `serverTime` + 그 뒤 지난 시간)은 `recruiting_application.client_requested_at`에 남기기만 한다. 분쟁 근거와 유예 조정용이고 판정에는 쓰지 않는다. 보내지 않거나 도착 시각과 하루 넘게 차이 나면 `null`이다(조작한 값이 DB 범위를 넘어 제출을 실패시키지 않게).
- 락은 둘이다(`RecruitingConcurrencyLockService.lockNewApplicant`). 먼저 회차·회원 제출 락을 기다리지 않고 잡는다(`pg_try_advisory_xact_lock`). 못 잡으면 같은 회원의 제출이 처리 중이므로 바로 `409 RECRUITING-0334`다. 연타 요청이 DB 연결을 오래 쥐지 않게 하려는 것이다. 다음 기수·회원 락은 운영진 작업과 겹쳐도 거절하지 않도록 `app.recruiting.submission.applicant-lock-timeout`(기본 10초)까지 기다린다. 회원 키와 이메일 키를 차례로 잡으므로 키마다 이 시간까지 기다린다. 넘기면 `409 RECRUITING-0322`이고, 운영진 경로는 3초 그대로다. 대기 시간은 `SET LOCAL lock_timeout`이라 그 트랜잭션의 다른 락 대기에도 적용된다. 두 설정은 부팅 때 범위를 검사한다(유예 0~10분, 락 대기 1ms~30초). 락을 잡은 뒤 같은 기수 지원서를 읽는다. 동시에 여러 번 보내도 지원서는 하나이고, 다른 요청은 `0334`(앞 요청이 처리 중) 또는 `0301`(앞 요청이 끝남)이다. DB 유니크 충돌도 새 지원서 저장(`saveNew`)에서 `409 RECRUITING-0301`로 바꾼다. 지원서는 form 답변을 저장한 뒤 INSERT하므로, 답변 오류가 함께 있으면 form 오류가 먼저 나온다.
- 서버 탓으로 끝난 제출(5xx, 락 대기 초과 `0322`, 연결 대기 초과, 커밋 실패)은 `RecruitingSubmissionFailureRecorder`가 구조화 로그 `recruiting_application_submit_failed`와 지표 `recruiting.application.submit.failures{code}`로 남긴다. 회원 ID, 공고 ID, 도착 시각, 오류 코드(또는 예외 이름)만 담고 답변·이메일·예외 메시지는 남기지 않는다. 마감 뒤 누락을 찾을 때 이 기록으로 회원을 찾는다.
- 프론트는 응답의 `serverTime`으로 기기 시계와의 차이를 구해 종료 시각에 버튼을 닫는다. 제출을 자동으로 다시 보내지 않고, 응답이 애매하면 몇 초 뒤 내 지원서 목록을 조회한다. 부하 테스트에서 타임아웃 직후(약 50ms 뒤) 조회한 16명 중 10명은 실제로 저장됐는데 목록에 없었다. 서버가 아직 커밋하기 전이었다(`docs/loadtest/runs/2026-12-14-recruiting-submit`). 지원자가 다시 눌러 보내는 것은 안전하다. 처리 중이면 `0334`, 저장됐으면 `0301`이다.
- 판정 뒤 운영진이 회차를 마감해 form이 닫히면 form 응답 생성·답변 저장·제출에서 나오는 `409 FORM-0028`을 `409 RECRUITING-0332`로 바꾼다(`RecruitingApplicationFormResponseWriter`). 다른 form 오류는 그대로이고, 회차 행은 잠그지 않으며 트랜잭션 전체가 롤백된다.
- form 응답은 초안 만들기 → 답 넣고 제출(`RecruitingApplicationFormResponseWriter`)로 끝낸 뒤, 지원서를 제출 상태로 한 번 INSERT한다(`saveNew`). 지원서를 초안으로 먼저 넣고 UPDATE하지 않는다.
- 공고 판정은 지원 양식·회차·시즌을 fetch join 한 쿼리로 읽는다(`LoadRecruitingApplicationFormPort.findActiveByRoundId`·`listActiveBySeasonId`). 회원 조회와 form 안의 반복 읽기는 각 모듈 몫이라 그대로 두었다. 요청별 쿼리 수와 넘길 개선안은 `docs/loadtest/runs/2026-12-14-recruiting-submit/perf.md`에 있다.
- 답변 목록(`selectedOptionIds`·`fileIds`·`times`)에 빈 값이 있으면 요청 검증에서 `400 COMMON-400`이다. 답변은 form에 넘기기 전에 `RecruitingApplicationAnswerGuard`가 본다: 고른 파트 밖 문항 `400 RECRUITING-0324`, 면접 칸 밖 시각 `400 RECRUITING-0333`, 한 답에 파일 여러 개나 링크와 파일을 함께 보냄 `400 RECRUITING-0335`, 내가 올린 포트폴리오가 아닌 파일 `403 STORAGE-0016`, 업로드 완료로 등록하지 않은 파일 `400 STORAGE-0002`, 없는 파일 `404 STORAGE-0001`. 형식·필수 문항은 form이 본다(필수 누락 `400 FORM-0010`). 실패하면 지원서·form 응답·답변을 하나도 남기지 않는다.
- 포트폴리오는 링크(`textValue`)나 PDF 파일 하나(`fileIds`) 중 하나로 낸다(피그마 지원하기 화면: "링크를 입력하거나 파일을 첨부하세요. 파일은 200MB 이하의 PDF 파일만"). 리크루팅 화면에서 파일을 받는 문항은 포트폴리오뿐이라 검사는 문항 유형을 보지 않고 `fileIds`가 있는 답에 건다.
- 포트폴리오 파일은 준비(`206`) → 업로드 URL로 PUT → 완료(`207`) → 제출의 `fileIds` 순서다(`RecruitingPortfolioUploadV2CommandService`). 준비는 지원 가능 여부와 같은 판정을 유예 없이 해서 지원할 수 없으면 첫 사유 오류로 거절하고, storage에 `PORTFOLIO` 카테고리(PDF, 200MB)로 URL을 요청한다. 완료는 본인이 준비한 `PORTFOLIO` 파일만 받는다(`ManageFileUseCase.confirmUploadForOwner`). 학교 로고 업로드(`ADMIN-216`·`217`)와 같은 모양이다. 공용 `POST /api/v1/storage/prepare-upload`는 카테고리를 막지 않아 여전히 `PORTFOLIO` 파일을 만들 수 있다. 막는 일은 storage 담당에게 넘길 개선이다.
- 체크박스 문항에 같은 선택지 ID를 두 번 보내면 form에 넘기기 전에 한 번으로 줄인다(`RecruitingApplicationQuestionScopeInfo.withoutRepeatedCheckboxOptions`). 라디오처럼 하나만 고르는 문항의 중복은 그대로 넘겨 `400 FORM-0023`이다.
- 면접 가능 시간 칸(`RecruitingInterviewSlots`)은 회차 면접 기간의 날짜마다 한국 시간 09:00~20:00을 30분으로 나눈 칸 중 면접 기간 안에 완전히 들어가는 칸의 시작 시각이다(첫날은 시작 시각부터, 마지막 날은 칸 끝이 종료 시각을 넘지 않는 칸까지). 면접이 없는 회차는 칸이 없다. 양식 조회의 `interviewSlots`와 제출 검사(`0333`)가 같은 계산을 쓴다.
- 지원자에게 보이는 결과는 `RecruitingApplicantResult.of(status, round, now)`가 발표 시각을 반영해 `PENDING`·`DOCUMENT_PASSED`·`ACCEPTED`·`REJECTED`로 계산한다. 서류를 통과한 지원서(면접 단계, 최종 판정)는 서류 발표부터 `DOCUMENT_PASSED`이고, 최종 판정은 최종 발표 전까지 서류합격으로만 보인다. 제출 상태(`SUBMITTED`)는 서류 발표 뒤에도 `PENDING`이다. 발표 시각 정각부터 발표 후다. 작성 중·철회 지원서는 지원자 화면에 나오지 않으므로 계산하지 않는다(`400 RECRUITING-0300`). 부르는 쪽이 미리 거른다.
- 면접 쪽은 `GetRecruitingApplicationInterviewAvailabilityUseCase.getByApplicationId`로 제출한 지원서의 면접 가능 시간(SCHEDULE 답, 같은 시각은 한 번, 오름차순)을 읽는다. 웹 API는 없고 권한 검사는 부르는 쪽이 한다.
- 운영 확인: 발표 시각이 비어 있는 회차의 지원서는 결과가 계속 `PENDING`으로 보인다. 회차 발행 때 발표 시각이 필수인지 확인한다.

`RecruitingApplicationV2Controller`가 `GetRecruitingApplicationEligibilityUseCase`, `SubmitRecruitingApplicationV2UseCase`, `ManageRecruitingPortfolioUploadV2UseCase`를, `RecruitingNoticeV2Controller`가 `GetRecruitingApplicationFormV2UseCase`를 호출한다. `RecruitingApplicationEligibilityEvaluator`가 회원 → 지원자, 공고 ID → 공고, 같은 기수 지원서 → 정책 순서로 판단 재료를 모으고, `RecruitingApplicationV2CommandService`는 제출 순서만 잡는다.

### V2 내 지원서

로그인 회원이 제출한 지원서와 그 답변을 본다. 기수·학교와 상관없이 내가 제출한 지원서를 모두 보여 주며, v1로 낸 지원서와 지난 기수·전학 전 학교 지원서도 들어간다.

| operationId | API | 응답 |
|---|---|---|
| `RECRUITING-APPLICATION-203` | `GET /api/v2/recruiting/applications` | `applications[]`: `applicationId`, `submittedAt`, `result`, `noticeStatus`, `notice`(마감 공고 카드 모양) |
| `RECRUITING-APPLICATION-204` | `GET /api/v2/recruiting/applications/{applicationId}` | `applicationId`, `appliedTrack`(1지망), `submittedAt`, `result`, `noticeStatus`, `notice`(공고 본문 모양) |
| `RECRUITING-APPLICATION-205` | `GET /api/v2/recruiting/applications/{applicationId}/answers` | 공고·학교·지원 파트, `interviewSlots`, 지원서 양식 모양의 `sections[].questions[].answer` |

- 보이는 지원서는 `RecruitingApplication.isShownToApplicant(memberId)`가 판단한다. 본인 지원서이고, 지원자 상태가 `SUBMITTED`(작성 중·철회가 아님)이며, 회차가 지워지지 않았어야 한다. 결과(`RecruitingApplicantResult.of`)를 계산하기 전에 거른다. 그러지 않으면 작성 중·철회 지원서 하나 때문에 목록 전체가 `400 RECRUITING-0300`으로 실패한다.
- 없는 지원서, 남의 지원서, 작성 중·철회 지원서, 지워진 회차의 지원서는 모두 `404 RECRUITING-0004`로 같은 응답이다. 답변 조회는 지원서에 연결된 form 응답의 ID·폼 ID·응답자가 지원서와 다를 때도 같은 404다(`isAnsweredBy`).
- 목록은 제출 시각이 늦은 것부터 정렬한다. 제출 시각이 같으면 ID가 큰 것이 먼저이고, 제출 시각이 없으면 맨 뒤다(`RecruitingApplication.NEWEST_SUBMITTED_FIRST`). 공고 칩(`noticeStatus`, `RecruitingNoticeStatus`)은 공고 탭과 같은 `RecruitingRound.isClosedAt(now)`로 `OPEN`·`CLOSED`를 정한다. 공고 값은 지금 회차 값이다.
- 학교는 지원한 회차 시즌의 `schoolId`로 학교 원장(`GetSchoolUseCase.listDetailsByIds`)을 한 번에 읽는다(`RecruitingSchoolReader`). 이 조회는 기수 참여(`gisu_school_participation`)·지부 배정을 조건으로 하지 않는다. 그래서 학교가 기수 참여에서 빠지거나 지부 배정이 풀려도 이름과 로고가 그대로 보인다. 회원의 지금 학교도 보지 않으므로 전학한 회원에게도 원래 학교가 보인다. 학교 행 자체가 없으면 학교 이름·로고만 `null`로 두고 지원서는 그대로 보인다.
- 답변의 섹션은 공통 섹션과 지원한 파트(1지망·2지망) 섹션이다(`RecruitingApplicationFormSectionAssembler.assembleFor`). 문항은 지금 활성 문항이 아니라 내가 답한 문항이다(`GetFormUseCase.getFormWithStructureByQuestionIds`). 화면에 나오는 섹션의 답만 파일을 읽고 조립한다. 지원 파트 밖 섹션에 남은 파일은 서명하지 않는다.
- 답이 하나도 없는 지원서는 form이 모든 섹션을 문항 없이 돌려준다. 그래서 공통·지원 파트 섹션이 빈 채로 나온다. 답이 하나라도 있으면 답한 문항이 없는 섹션은 빠진다. v1·v2 제출은 허용 문항의 빈 답을 저장하므로 실제로는 거의 생기지 않는다. 지금 동작 그대로 둔다.
- 지워진 선택지는 답할 때 남긴 내용과 `optionId: null`로 준다. 제출 뒤 지운 첨부 파일은 `deleted: true`이고 이름·주소는 `null`이다. 파일은 답 전체에서 ID를 모아 `GetFileUseCase.findAllByIds`로 한 번에 읽는다(`RecruitingAnswerFileReader`).
- 면접 칸(`interviewSlots`)은 지금 회차 기준으로 지원서 양식 조회와 같은 계산이다. 고른 시각(`answer.times`)은 칸 밖이어도 모두 오름차순으로 준다.
- 쿼리 수는 지원서 수·문항 수와 상관없이 고정이다. 목록과 상세는 각각 4번, 답변은 13번이다. 자동 테스트가 아니라 통합 테스트를 돌릴 때의 SQL 로그(`LOGGING_LEVEL_ORG_HIBERNATE_SQL=DEBUG`)로 한 번 확인했다.

`RecruitingMyApplicationV2Controller`가 `ListMyRecruitingApplicationsV2UseCase`, `GetMyRecruitingApplicationV2UseCase`, `GetMyRecruitingApplicationAnswersV2UseCase`를 호출한다. `RecruitingMyApplicationV2QueryService`와 `RecruitingSubmittedAnswersV2QueryService`는 순서만 잡는다. 실제 일은 아래 컴포넌트가 나눠 맡는다.

- 보이는 지원서 읽기: `RecruitingMyApplicationReader`
- 학교 읽기: `RecruitingSchoolReader`
- 파일 읽기: `RecruitingAnswerFileReader`
- 섹션 조립: `RecruitingApplicationFormSectionAssembler`
- 답 조립: `RecruitingSubmittedAnswerAssembler`

### V2 후속 작업

| 담당 | 범위 |
|---|---|
| A · 중앙 설정 | 기수·학교·지부 배정과 커리큘럼 |
| B · 모집 인원 설정 | TO 조회·일괄 저장·자동 배정 |
| C · 지원자 모집 공고 | 진행·마감 공고 조회, 로그인 후 본인 지원 상태 조회와 초안 생성 |

### V2 기수별 지부 배정

대상 기수의 중앙 운영진과 지부장은 배정판을 조회하고 중앙 운영진은 배정을 일괄 저장할 수 있다. 일반 운영진은 선택한 직책의 `challengerRoleId` 쿼리 값을 보내며, 슈퍼 관리자 모드는 이 값을 생략한다. 배정판에는 학교 설정 화면에서 수정한 대상 기수의 학교 이름이 표시된다. 저장은 `revision`을 확인하고 대상 기수의 지부·학교 배정을 한 트랜잭션에서 적용한다. 기존 학교 지부 변경 API도 배정을 바꾸는 기수의 잠금을 먼저 획득한다.

### V2 기수별 커리큘럼

대상 기수의 운영진은 목록과 상세를 조회할 수 있다. 파트별 편집 데이터 조회와 저장은 중앙 운영진에게 허용된다. 일반 운영진은 선택한 직책의 `challengerRoleId` 쿼리 값을 보내며, 슈퍼 관리자 모드는 이 값을 생략한다. 기존 코드 기반 파트 API는 파트마다 커리큘럼 한 건을 관리하고, 화면의 카드는 그 커리큘럼의 주차에 대응한다. 목록은 카드별 워크북·미션 수를, 상세는 워크북별 미션을 제공한다.

파트 저장 시 `weeks`와 `workbooks` 배열 순서가 화면 표시 순서가 된다. 주차 번호와 활동 기간은 배포 일정에 사용된다. 한 요청에서 기존 주차의 번호를 서로 바꿀 수 있으며 최종 번호와 부록 여부가 겹치면 저장이 거부된다. 워크북의 `missions`를 생략하면 기존 미션을 유지하고 빈 배열을 보내면 삭제 가능한 미션을 제거한다. 기존 배포 및 제출 데이터 관련 변경 제한과 `revision` 검증을 적용한다.

활동 파트를 등록한 기수는 `GET /api/v2/recruiting/admin/gisus/{gisuId}/activity-parts/{partId}/curriculums`로 조회하고 같은 경로의 `PUT`으로 편집본을 저장한다. 활동 파트는 `curriculums[].workbooks[].missions[]` 구조를 사용한다. 최초 `revision`은 `"0"`이고, 오래된 버전으로 저장하면 `409 CURRICULUM-0040`을 반환한다. 저장된 항목의 UUID는 이후 수정에서 유지하며 배열 순서와 누락된 항목의 삭제를 반영한다. 최고 관리자와 중앙 운영진은 편집할 수 있고, 대상 기수 지부장과 학교 운영진은 조회할 수 있다.

같은 경로의 `POST .../curriculums/publish`로 현재 편집본의 `revision`을 보내면 다음 날 한국 시간 00:00 반영을 예약한다. 응답은 `revision`, `updatedAt`, `requestedAt`, `effectiveAt`을 제공한다. 같은 버전으로 재요청하면 기존 예약을 돌려준다. 목록의 `currentPublication`과 `pendingPublication`으로 현재 공개 버전과 예약 버전을 확인한다. 편집 권한이 없는 운영진에게는 반영 시각이 지난 게시본만 내려준다.

## GraphQL API

GraphQL은 REST V1과 같은 UseCase를 사용한다. CSV는 REST에서 제공한다.

### Query

`recruitingRoundGroups`, `recruitingRoundTitleAvailable`, `recruitingSeasonConfiguration`, `recruitingRoundEvaluators`, `recruitingRoundInterviewQuestions`, `recruitingApplicationInterviewQuestions`, `recruitingApplicationEvaluations`, `recruitingInterviewSchedule`, `recruitingInterviewSession`, `recruitingInterviewSessions`, `recruitingInterviewScheduleBoard`, `recruitingStatusSummary`, `recruitingDecisionHistories`, `recruitingRoundApplications`, `recruitingRoundApplication`

### Mutation

`createRecruitingSeason`, `updateRecruitingSeason`, `replaceRecruitingSeasonTrackQuotas`, `createRecruitingRound`, `updateRecruitingRoundStatus`, `updateRecruitingRound`, `upsertRecruitingApplicationForm`, `cloneRecruitingRound`, `deleteRecruitingRound`, `addRecruitingRoundEvaluator`, `removeRecruitingRoundEvaluator`, `createRecruitingRoundInterviewQuestion`, `updateRecruitingRoundInterviewQuestion`, `deactivateRecruitingRoundInterviewQuestion`, `createRecruitingApplicationInterviewQuestion`, `updateRecruitingApplicationInterviewQuestion`, `deactivateRecruitingApplicationInterviewQuestion`, `decideRecruitingDocument`, `decideRecruitingFinal`, `prepareRecruitingRegistration`, `cancelRecruitingRegistration`, `confirmRecruitingRegistration`, `skipRecruitingInterview`, `requestRecruitingInterviewAvailability`, `submitRecruitingInterviewAvailability`, `confirmRecruitingInterviewSchedule`, `createRecruitingInterviewSession`, `updateRecruitingInterviewSession`, `deleteRecruitingInterviewSession`, `confirmRecruitingInterviewSchedules`, `submitRecruitingApplicationEvaluation`

`RECRUITING-SCHEDULE-001`은 `PUT /api/v1/recruiting/applications/{applicationId}/interview-schedule/availability`로 로그인한 면접 대상 지원자 본인이 실행한다. body는 `{"times":["2026-08-12T10:00:00Z"]}`처럼 비어 있지 않은 ISO-8601 `Instant` 목록이며, `times`와 각 요소는 null일 수 없다. Round에 연결된 면접 가능 시간용 published·기명 Form에는 지정된 `SCHEDULE` 질문 하나만 필수여야 한다. 15분 단위 정렬은 이 Form의 `SCHEDULE` 답변 검증이 담당한다. 각 시간은 `interviewStartAt <= t < interviewEndAt`를 만족해야 하며, 기간 밖 시간은 `400 RECRUITING-0413`이다. 성공하면 Form에 기명 최종 응답을 즉시 제출하고 그 FormResponse ID를 일정에 저장하며 일정 상태는 `AVAILABILITY_SUBMITTED`가 된다. 일반 지원서 Form의 시간 답변, 익명/email-link, 일정 재제출은 이 계약에 포함하지 않는다.

GraphQL `submitRecruitingInterviewAvailability(applicationId: ID!, input: SubmitRecruitingInterviewAvailabilityInput!): Boolean!`도 같은 인증·제출 규칙을 사용한다. `SubmitRecruitingInterviewAvailabilityInput`은 `times: [Instant!]!`이고, 성공하면 `true`를 반환한다. FormResponse ID와 일정 상세는 이 mutation의 반환값에 포함하지 않는다.

운영진 면접 세션 API는 REST와 GraphQL에서 동일한 세션 CRUD를 제공한다. 세션의 `slotDurationMinutes`는 15분의 양의 배수이며, `recruitingInterviewScheduleBoard`는 `date`를 `Asia/Seoul` 자정 기준으로 해석해 세션별 슬롯 길이로 계산한다. 여러 지원자 배정은 `confirmRecruitingInterviewSchedules`(REST `.../interview-schedule/confirmations`)로 한 번에 원자 확정하고, 세션·지원자·가능 응답을 잠근 뒤 일부라도 실패하면 전체를 반영하지 않는다. 기존 단건 confirmation facade는 `sessionId`를 필수로 받아 동일한 세션 슬롯 확정 경로를 호출한다.

단건 facade는 `endsAt`·`location`이 세션에서 계산한 값과 일치할 때만 확정한다. batch 확정은 실제 PostgreSQL 동시성 테스트에서 같은 슬롯 경쟁 한 건 성공, 서로 다른 슬롯의 병렬 성공, 동일 지원서 중복 방지와 부분 실패 rollback을 검증한다.

정확한 input/output 계약은 [`recruiting.graphqls`](../../../monolith/src/main/resources/graphql/recruiting.graphqls)를 기준으로 한다.

## CSV와 민감정보

CSV header는 다음으로 고정한다.

```text
gisuId,schoolId,roundType,roundNo,applicationId,maskedEmail,firstChoiceTrack,secondChoiceTrack,acceptedTrack,status,registrationStatus,submittedAt
```

원문 email, 이름, Form 답변, 평가 comment와 면접 질문은 포함하지 않는다.

## 후속 작업

- Form 시작·종료 기한 공개 UseCase가 생기면 Round 접수 기간과 Form window를 동기화한다.
- Form schedule question과 응답 교집합은 GitHub Issue #1146 범위다.
- Thymeleaf HTML 메일 계약 강화와 확정 메일은 GitHub Issue #1147 범위다.
- 통합 모집 권한 조회 API는 policy engine 변경이 반영된 뒤 구현한다.
