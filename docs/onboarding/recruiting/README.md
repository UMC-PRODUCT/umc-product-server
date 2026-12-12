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
| `RecruitingApplication` | Round별 동일 정규화 email 또는 동일 member 지원은 한 건만 허용한다. `applicationKey`는 `[A-Z0-9]{6}`이며 `(email, key)`가 유일하다. |
| `RecruitingApplication` 선택 | 1지망은 필수. 2지망은 Round가 허용할 때만 가능하고 1지망과 달라야 한다. `acceptedTrack`은 최종 합격 시 1·2지망 중 하나다. |
| `RecruitingApplication` 익명 | 원문 email을 trim/lowercase해 저장한다. 활성 PRIVACY 약관 ID와 서버 동의 시각, 내부 Form access key가 필요하다. 지원 키와 Form access key는 관리자 응답, CSV와 로그에 노출하지 않는다. |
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

`RECRUITING-PUBLIC-001` 공개 Round 목록은 지원자의 모집 탐색용이다. `gisuId`를 필수로 받고 `chapterId`, `schoolIds`, `roundIds`, `schoolName`, `seasonId`, `track`, `phase`, `sort`를 선택적으로 받는다. ID 목록 내부는 OR, 서로 다른 필터끼리는 AND이며 학교명은 trim 후 대소문자를 무시한 부분 일치다.

- 기본 `phase=OPEN`: `Round OPEN + Form PUBLISHED + start <= now < end`인 지원 가능한 모집만 제공한다.
- `phase=PAST`: CLOSED이거나 접수 종료 시각에 도달한 모집을 제공한다.
- DRAFT Round와 DRAFT Form은 공개하지 않는다.
- 정렬은 `NEWEST`, `REGISTERED`, `RECRUITMENT`만 허용한다.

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

## 지원과 재지원

- 로그인 지원자는 CurrentMember로 초안 생성, 수정, 제출, 철회를 수행한다.
- 익명 지원자는 생성 시 한 번 받은 `applicationKey`와 email로 조회, 수정, 제출, 철회를 수행한다.
- 회원·익명 지원서 조회 응답은 `gisuId`와 `roundId`를 제공하며, 화면에 필요한 모집 정보는 공개 모집 목록 API의
  `roundIds` 필터로 분리 조회한다.
- credential은 URL에 넣지 않고 body 또는 GraphQL variables로 전달한다.
- credential 조회·수정·제출·철회는 client IP 기준 동일한 분당 5회 bucket을 공유한다.
- 제출 완료 지원서도 접수 종료 전에는 Form scope를 유지해 수정할 수 있다.
- 같은 Round의 중복 지원은 상태와 무관하게 금지한다.
- 이후 Round 재지원은 이전 지원이 `DOCUMENT_FAILED`, `FINAL_FAILED`, `CANCELLED`일 때만 허용한다.
- 같은 대상 기수의 어느 학교에서든 `FINAL_PASSED`가 있으면 재지원과 중복 합격을 금지한다.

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

### 공개 및 지원자

| Method | URI | 역할 |
|---|---|---|
| GET | `/api/v1/recruiting/public/rounds` | 지원 가능 또는 지난 Round를 Season별로 조회 |
| GET | `/api/v1/recruiting/public/forms/{applicationFormId}/structure` | 선택한 1·2지망 scope의 Form 구조 조회 |
| POST | `/api/v1/recruiting/public/applications` | 익명 지원서 초안 생성 |
| POST | `/api/v1/recruiting/public/applications/lookup` | email + applicationKey로 익명 지원서 조회 |
| PUT | `/api/v1/recruiting/public/applications` | 익명 지원서 수정 |
| POST | `/api/v1/recruiting/public/applications/submit` | 익명 지원서 제출 |
| POST | `/api/v1/recruiting/public/applications/cancel` | 익명 지원서 철회 |
| GET | `/api/v1/recruiting/applications` | 로그인 회원 본인 지원 내역 조회. 비회원 조회와 동일한 결과 공개 정책 적용 |
| POST | `/api/v1/recruiting/applications` | 로그인 지원서 초안 생성 |
| PUT | `/api/v1/recruiting/applications/{applicationId}` | 로그인 지원서 수정 |
| POST | `/api/v1/recruiting/applications/{applicationId}/submit` | 로그인 지원서 제출 |
| PATCH | `/api/v1/recruiting/applications/{applicationId}/cancel` | 로그인 지원서 철회 |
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

`RECRUITING-ADMIN-201` (`GET /api/v2/recruiting/admin/gisus/{gisuId}`)은 기수 ID·번호, 활동 시작·종료 시각, 활성 여부를 조회한다. 기수 정보는 Organization의 `GetGisuUseCase`에서 가져온다.

- 기수 목록·생성·상세·수정·삭제에서 운영진은 선택한 본인 직책의 `challengerRoleId` 쿼리 값을 보낸다. 총괄·부총괄 직책과 슈퍼 관리자 모드는 모든 기수의 상세를, 그 외 운영진은 선택한 직책이 속한 기수의 상세를 조회할 수 있다.
- 서버는 로그인 회원이 요청한 직책을 보유하는지 검증한다. 직책 ID를 생략한 경우 서버가 `SUPER_ADMIN` 권한을 확인한다. 일반 운영진의 ID 생략, 미존재 직책 ID, 타인 직책 ID는 `403 AUTHORIZATION-0002`를 반환한다.
- `challengerRoleId` 값이 `0`, 음수 또는 정수로 변환할 수 없는 형식이면 `400 COMMON-400`을 반환한다.
- `canDelete`는 대상 기수 총괄·부총괄, 설정 초기화 담당자, `SUPER_ADMIN`에게 `true`다. `canEdit`은 같은 권한을 가진 사용자가 비활성 기수를 요청할 때 `true`다. `canEditParts`는 같은 관리 권한이 있을 때 활성 상태에 관계없이 `true`다. 활동 종료 시각부터는 `canDelete`가 `false`이며 삭제는 `409 ORGANIZATION-0106`으로 거부된다. 연결 데이터 조건은 삭제 요청에서 확인한다.
- 기수 ID가 양의 정수가 아니면 `400 COMMON-400`, 미로그인은 `401`, 권한 부족은 `403 AUTHORIZATION-0002`, 조회 권한을 통과했으나 기수가 없으면 `404 ORGANIZATION-0020`을 반환한다. 오류는 플랫폼 공통 응답 형식을 사용한다.

`RecruitingGisuV2Controller`가 `GetRecruitingGisuDetailV2UseCase`를 호출한다. `RecruitingGisuV2QueryService`는 조회 권한을 확인한 뒤 기수 정보를 가져오고, 역할에 따른 관리 권한을 계산한다. Swagger의 응답 스키마는 `RecruitingGisuDetailV2Response`다.

### V2 관리자 기수 생성

`RECRUITING-ADMIN-203` (`POST /api/v2/recruiting/admin/gisus`)은 기존 기수의 본인 총괄·부총괄 직책을 `challengerRoleId` 쿼리 값으로 전달해야 생성할 수 있다. 슈퍼 관리자 모드는 직책 ID를 생략한다. 총괄단 직책을 보유한 회원도 학교 회장 등 다른 직책으로 요청하면 `403 AUTHORIZATION-0002`를 반환한다.

생성 요청의 `parts`에 활동 파트 이름을 보내면 기수와 함께 저장한다. 이름의 앞뒤 공백을 제거한 뒤 빈 이름과 중복 이름은 `400 RECRUITING-0600`으로 거부한다. 기존 요청은 `parts`를 생략할 수 있다. 생성과 상세 조회의 `parts` 응답은 `partId`, `name`을 등록 순서대로 제공한다.

비활성 기수를 생성한 총괄·부총괄은 기존 총괄단 역할이 유효한 동안 그 기수의 리크루팅 설정을 초기화할 수 있다. 기수를 처음 활성화하면 초기화 권한이 종료된다.

### V2 관리자 활동 파트 이름 수정

`RECRUITING-ADMIN-204` (`PATCH /api/v2/recruiting/admin/gisus/{gisuId}`)의 선택 필드 `parts`에 `[{"partId":34,"name":"Web PE"}]`를 보내면 해당 파트의 이름을 수정한다. ID와 등록 순서가 유지되며, 보내지 않은 파트는 기존 이름을 유지한다. `parts` 생략이나 빈 배열은 활동 파트를 바꾸지 않는다.

대상 기수의 기존 수정 권한을 적용한다. 활성 기수는 이름 변경만 허용하며, 기수 번호 또는 기간을 함께 보내면 기존 오류인 `409 ORGANIZATION-0101`을 반환한다. 대상 기수에 없는 파트 ID는 `404 RECRUITING-0601`, 중복된 파트 ID나 공백·중복 이름은 `400 RECRUITING-0600`을 반환한다. 성공 응답 형식은 기존과 같으며 바뀐 이름은 기수 상세의 `parts`나 파트별 커리큘럼 조회에서 확인할 수 있다.

### V2 기수별 학교 설정

대상 기수 운영진은 참여 학교 목록과 상세를 읽을 수 있다. 중앙 운영진(총괄·부총괄·운영국원·교육국원)과 `SUPER_ADMIN`은 학교 등록·편집·참여 해제가 가능하다. 지부장은 대상 기수에서 담당 지부에 배정된 본인 학교만 편집하고, 학교 운영진은 해당 직책으로 담당하는 학교를 편집한다. 목록·상세의 `canEdit`, 학교 정보 수정과 기존 로고 준비·완료는 같은 편집 권한을 적용한다.

일반 운영진은 학교 API의 `challengerRoleId` 쿼리에 선택한 직책 ID를 전달한다. 슈퍼 관리자 모드는 이 값을 생략한다.

목록은 학교명·약칭 검색, `chapterId` 필터와 이름·지부·인원 정렬을 지원한다. `memberCount`는 대상 기수에서 활동 중이거나 수료한 학교 회원 수다. 학교 정보 수정은 대상 기수 참여에 적용된다. 기수가 삭제되면 그 기수의 학교 참여와 설정을 함께 정리한다. 신규 학교 등록에는 확인된 로고가 필요하며, 기존 학교 연결에는 `schoolId`만 전달한다.

기존 학교의 로고 업로드 준비와 확인에는 `schoolId` 쿼리 값을 함께 전달한다. 신규 학교용 로고를 업로드할 때는 생략한다. 로고 준비 요청은 PNG·SVG와 최대 5 MiB를 지원한다. SVG는 응답의 업로드 헤더에 포함된 `Content-Disposition` 값을 그대로 전달한다. 학교 수정 요청의 `logoFileId`로 교체하고 `removeLogo: true`로 제거한다.

### V2 지원자 공고 조회

지원자 API는 로그인 회원의 학교(`Member.schoolId`)와 오늘 날짜의 기수(`GetGisuUseCase.findGisuByDate`)로 범위를 정한다. 학교가 없는 회원은 `400 MEMBER-0009`, 미로그인은 `401`이다. 공고 ID(`noticeId`)는 회차(Round) ID이고, 공고 제목은 회차 제목이다.

| operationId | API | 응답 |
|---|---|---|
| `RECRUITING-NOTICE-201` | `GET /api/v2/recruiting/notices/open` | 지금 서류를 접수하는 공고 하나. 여러 건이면 먼저 만든 공고(경고 로그). 없으면 `notice`가 `null`이다. |
| `RECRUITING-NOTICE-202` | `GET /api/v2/recruiting/notices/closed` | 마감된 공고 목록(`notices[]`). 정규 모집 → 추가 모집 1차 → 2차 순이고, 없으면 빈 배열이다. |
| `RECRUITING-NOTICE-203` | `GET /api/v2/recruiting/notices/{noticeId}` | 공고 본문(`RecruitingNoticeDetailV2Response`). 진행 중·마감 탭에 보이는 공고만 볼 수 있다. 진행 중 공고는 `/notices/open`이 보여주는 공고뿐이다. |

- 기수 사이 공백기에는 `generation`이 `null`이고 공고는 비어 있다.
- 마감은 `RecruitingRound.isClosedAt(now)`가 판정한다. 회차 상태가 `CLOSED`이거나 서류 접수 종료 시각이 지났으면 마감이다. v1 공개 목록의 마감 필터도 같은 메서드를 쓴다.
- 표시 순서는 `RecruitingRound.DISPLAY_ORDER`(정규 먼저 → 차수 번호 → ID)다. v1 공개 목록도 학교·시즌 정렬 뒤에 이 비교자를 쓴다.
- 초안(회차 `DRAFT`, 지원 양식이 없거나 `DRAFT`)은 목록과 본문에서 모두 제외한다.
- 본문은 다른 학교 공고, 지난 기수 공고, 기수 사이 공백기, 초안, 접수 시작 전 공고, 진행 중이지만 `/notices/open`이 고르지 않은 공고, 없는 공고에 모두 `404 RECRUITING-0002`를 반환한다. 존재 여부를 숨기려고 사유를 나누지 않는다.
- 목록 카드는 학교 이름·로고, 모집 파트, 서류 접수 기간을 보여 준다. 마감 공고가 한 건이면 화면이 본문 API를 바로 호출한다. 서버는 건수와 무관하게 목록만 준다.

`RecruitingNoticeV2Controller`가 `GetRecruitingNoticeV2UseCase`를 호출하고, `RecruitingNoticeV2QueryService`가 학교·기수 범위를 확인한다. 진행 중 공고 선택, 마감 목록, 공고가 탭에 보이는지는 `RecruitingNoticeV2Finder`가 판단하며 지원하기도 같은 Finder를 쓴다. 응답 스키마는 `RecruitingOpenNoticeV2Response`, `RecruitingClosedNoticesV2Response`, `RecruitingNoticeDetailV2Response`다.

### V2 지원하기

로그인 회원이 내 학교 공고에 지원서를 한 번에 제출한다. 임시저장·수정·철회와 익명 지원은 없다. 요청은 희망 파트(`firstChoice`) 하나와 답변만 받는다. 지원서 이름·이메일은 회원 이름(`Member.name`)·계정 이메일이고 2지망은 없다. 지원자 이름에는 공백을 쓸 수 없으므로 회원 이름의 공백 문자를 모두 지워 쓴다(`RecruitingApplicant.of`, `김 철수` → `김철수`). 양식의 이름 문항 답은 답변으로만 저장하고 회원 이름과 비교하지 않는다. 지원자에게 보이는 지원서 상태(`applicationState`)는 `NONE`·`SUBMITTED` 둘뿐이다(`RecruitingApplicationState.from`, 작성 중·철회는 `NONE`).

| operationId | API | 응답 |
|---|---|---|
| `RECRUITING-APPLICATION-201` | `GET /api/v2/recruiting/applications/eligibility?noticeId=` | `applicationState`, `canApply`, `applicationId`(제출했을 때만), `reasons[]`(지원할 수 없는 사유 전부) |
| `RECRUITING-NOTICE-204` | `GET /api/v2/recruiting/notices/{noticeId}/application-form` | 양식 섹션(COMMON·TRACK+파트, 모든 파트)·문항·선택지와 면접 가능 시간 칸(`interviewSlots`) |
| `RECRUITING-APPLICATION-202` | `POST /api/v2/recruiting/applications` | `201`, `applicationId`, `applicationState: SUBMITTED`, `appliedTrack` |

지원할 수 없는 사유는 `RecruitingApplicationEligibilityPolicy`가 아래 순서로 모두 모은다. 조회는 사유를 그대로 돌려주고, 제출은 첫 사유의 오류로 거절한다.

| 순서 | 사유 | 조건 | 제출 오류 |
|---|---|---|---|
| 1 | `NOT_MY_SCHOOL` | 공고 학교 ≠ 회원 학교 | `409 RECRUITING-0331` |
| 2 | `APPLICATION_CLOSED` | 회차 OPEN + 양식 PUBLISHED + 서류 접수 기간 안이 아님 | `409 RECRUITING-0332` |
| 3 | `ALREADY_APPLIED` | 이 공고에 지원서가 있음(철회 포함). 본인 작성 중 지원서는 제외 | `409 RECRUITING-0301` |
| 4 | `ACTIVE_IN_OTHER_SCHOOL` | 같은 기수 다른 학교(다른 회차)에 막는 지원서 | `409 RECRUITING-0302` |
| 5 | `ACTIVE_IN_GISU` | 같은 기수 다른 회차에 막는 지원서 | `409 RECRUITING-0303` |

- 이 공고(같은 회차)의 지원서는 `ALREADY_APPLIED`로만 세고 4·5번에서는 뺀다. 다른 학교 지원서는 `[ACTIVE_IN_OTHER_SCHOOL, ACTIVE_IN_GISU]`, 같은 학교 다른 회차 지원서는 `[ACTIVE_IN_GISU]`다.
- 막는 지원서는 `RecruitingApplication.blocksReapplicationAt(now)`가 판단한다. 작성 중·제출·면접 단계·최종 합격은 막는다(`RecruitingApplicationStatus.blocksReapplication`). 서류·최종 불합격은 그 결과의 발표 시각 전까지 막고(`RecruitingRound.isDocumentResultPublishedAt`·`isFinalResultPublishedAt`), 발표 시각이 비어 있으면 계속 막는다. 접수가 끝난 회차에 남은 작성 중 지원서는 막지 않는다.
- 같은 사람은 회원 ID 또는 정규화 이메일이 같은 지원서다(`listByGisuIdAndApplicant`).
- 같은 공고에 v1로 만든 본인 작성 중 지원서가 있으면 그 지원서를 이어서 제출한다. 이름·이메일은 회원 정보로, 희망 파트와 답변은 요청 값으로 바꾼다.
- 공고는 `RecruitingNoticeV2Finder`로 찾으므로 탭에 보이지 않는 공고는 `404 RECRUITING-0002`다. 다른 학교 공고는 지원 가능 여부 조회·제출에서는 `NOT_MY_SCHOOL` 사유이고, 양식 조회에서는 공고 본문과 같이 `404`다(`RecruitingNoticeV2Finder.getVisibleNoticeOfSchool`). 양식 조회는 마감 공고에 `409 RECRUITING-0332`를 반환한다. 마감 판정은 정책과 같은 `RecruitingApplicationForm.isAcceptingAt`이다.
- 제출은 요청 시각을 한 번 잡아 판단과 제출 시각(`submittedAt`)에 같은 값을 쓴다. 지원자 락(`lockNewApplicant`)을 잡은 뒤 같은 기수 지원서를 읽는다. 동시에 두 번 보내도 지원서는 하나이고 다른 요청은 `409 RECRUITING-0301` 또는 `0322`다. DB 유니크 충돌도 새 지원서 저장(`saveNew`)에서 `409 RECRUITING-0301`로 바꾼다.
- 판정 뒤 운영진이 회차를 마감해 form이 닫히면 form 응답 생성·답변 저장·제출에서 나오는 `409 FORM-0028`을 `409 RECRUITING-0332`로 바꾼다(`RecruitingApplicationFormResponseWriter`). 다른 form 오류는 그대로이고, 회차 행은 잠그지 않으며 트랜잭션 전체가 롤백된다.
- 답변 목록(`selectedOptionIds`·`fileIds`·`times`)에 빈 값이 있으면 요청 검증에서 `400 COMMON-400`이다. 답변은 form에 넘기기 전에 `RecruitingApplicationAnswerGuard`가 본다: 고른 파트 밖 문항 `400 RECRUITING-0324`, 면접 칸 밖 시각 `400 RECRUITING-0333`, 포트폴리오가 아닌 파일 `403 STORAGE-0016`. 형식·필수 문항은 form이 본다(필수 누락 `400 FORM-0010`). 실패하면 지원서·form 응답·답변을 하나도 남기지 않는다.
- 체크박스 문항에 같은 선택지 ID를 두 번 보내면 form에 넘기기 전에 한 번으로 줄인다(`RecruitingApplicationQuestionScopeInfo.withoutRepeatedCheckboxOptions`). 라디오처럼 하나만 고르는 문항의 중복은 그대로 넘겨 `400 FORM-0023`이다.
- 면접 가능 시간 칸(`RecruitingInterviewSlots`)은 회차 면접 기간의 날짜마다 한국 시간 09:00~20:00을 30분으로 나눈 칸 중 면접 기간 안에 완전히 들어가는 칸의 시작 시각이다(첫날은 시작 시각부터, 마지막 날은 칸 끝이 종료 시각을 넘지 않는 칸까지). 면접이 없는 회차는 칸이 없다. 양식 조회의 `interviewSlots`와 제출 검사(`0333`)가 같은 계산을 쓴다.
- 지원자에게 보이는 결과는 `RecruitingApplicantResult.of(status, round, now)`가 발표 시각을 반영해 `PENDING`·`ACCEPTED`·`REJECTED`로 계산한다. 발표 시각 정각부터 발표 후다. 작성 중·철회 지원서는 지원자 화면에 나오지 않으므로 계산하지 않는다(`400 RECRUITING-0300`). 부르는 쪽이 미리 거른다.
- 면접 쪽은 `GetRecruitingApplicationInterviewAvailabilityUseCase.getByApplicationId`로 제출한 지원서의 면접 가능 시간(SCHEDULE 답, 같은 시각은 한 번, 오름차순)을 읽는다. 웹 API는 없고 권한 검사는 부르는 쪽이 한다.
- 운영 확인: 발표 시각이 비어 있는 회차의 불합격 지원서는 같은 기수 재지원을 계속 막는다. 회차 발행 때 발표 시각이 필수인지 확인한다.

`RecruitingApplicationV2Controller`가 `GetRecruitingApplicationEligibilityUseCase`와 `SubmitRecruitingApplicationV2UseCase`를, `RecruitingNoticeV2Controller`가 `GetRecruitingApplicationFormV2UseCase`를 호출한다. `RecruitingApplicationEligibilityEvaluator`가 회원 → 지원자, 공고 ID → 공고, 같은 기수 지원서 → 정책 순서로 판단 재료를 모으고, `RecruitingApplicationV2CommandService`는 제출 순서만 잡는다.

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
- 학교는 지원한 회차 시즌의 `schoolId`로 학교 원장(`GetSchoolUseCase.listDetailsByIds`)을 한 번에 읽는다(`RecruitingApplicationSchoolReader`). 이 조회는 기수 참여(`gisu_school_participation`)·지부 배정을 조건으로 하지 않는다. 그래서 학교가 기수 참여에서 빠지거나 지부 배정이 풀려도 이름과 로고가 그대로 보인다. 회원의 지금 학교도 보지 않으므로 전학한 회원에게도 원래 학교가 보인다. 학교 행 자체가 없으면 학교 이름·로고만 `null`로 두고 지원서는 그대로 보인다.
- 답변의 섹션은 공통 섹션과 지원한 파트(1지망·2지망) 섹션이다(`RecruitingApplicationFormSectionAssembler.assembleFor`). 문항은 지금 활성 문항이 아니라 내가 답한 문항이다(`GetFormUseCase.getFormWithStructureByQuestionIds`). 화면에 나오는 섹션의 답만 파일을 읽고 조립한다. 지원 파트 밖 섹션에 남은 파일은 서명하지 않는다.
- 답이 하나도 없는 지원서는 form이 모든 섹션을 문항 없이 돌려준다. 그래서 공통·지원 파트 섹션이 빈 채로 나온다. 답이 하나라도 있으면 답한 문항이 없는 섹션은 빠진다. v1·v2 제출은 허용 문항의 빈 답을 저장하므로 실제로는 거의 생기지 않는다. 지금 동작 그대로 둔다.
- 지워진 선택지는 답할 때 남긴 내용과 `optionId: null`로 준다. 제출 뒤 지운 첨부 파일은 `deleted: true`이고 이름·주소는 `null`이다. 파일은 답 전체에서 ID를 모아 `GetFileUseCase.findAllByIds`로 한 번에 읽는다(`RecruitingAnswerFileReader`).
- 면접 칸(`interviewSlots`)은 지금 회차 기준으로 지원서 양식 조회와 같은 계산이다. 고른 시각(`answer.times`)은 칸 밖이어도 모두 오름차순으로 준다.
- 쿼리 수는 지원서 수·문항 수와 상관없이 고정이다. 목록과 상세는 각각 4번, 답변은 13번이다. 자동 테스트가 아니라 통합 테스트를 돌릴 때의 SQL 로그(`LOGGING_LEVEL_ORG_HIBERNATE_SQL=DEBUG`)로 한 번 확인했다.

`RecruitingMyApplicationV2Controller`가 `ListMyRecruitingApplicationsV2UseCase`, `GetMyRecruitingApplicationV2UseCase`, `GetMyRecruitingApplicationAnswersV2UseCase`를 호출한다. `RecruitingMyApplicationV2QueryService`와 `RecruitingSubmittedAnswersV2QueryService`는 순서만 잡는다. 실제 일은 아래 컴포넌트가 나눠 맡는다.

- 보이는 지원서 읽기: `RecruitingMyApplicationReader`
- 학교 읽기: `RecruitingApplicationSchoolReader`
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

`publicRecruitingRounds`, `recruitingApplicationFormStructure`, `recruitingApplicationByCredential`, `recruitingApplication`, `recruitingRoundGroups`, `recruitingRoundTitleAvailable`, `recruitingSeasonConfiguration`, `recruitingRoundEvaluators`, `recruitingRoundInterviewQuestions`, `recruitingApplicationInterviewQuestions`, `recruitingApplicationEvaluations`, `recruitingInterviewSchedule`, `recruitingInterviewSession`, `recruitingInterviewSessions`, `recruitingInterviewScheduleBoard`, `recruitingStatusSummary`, `recruitingDecisionHistories`, `recruitingRoundApplications`, `recruitingRoundApplication`

### Mutation

`createRecruitingSeason`, `updateRecruitingSeason`, `replaceRecruitingSeasonTrackQuotas`, `createRecruitingRound`, `updateRecruitingRoundStatus`, `updateRecruitingRound`, `upsertRecruitingApplicationForm`, `cloneRecruitingRound`, `deleteRecruitingRound`, `addRecruitingRoundEvaluator`, `removeRecruitingRoundEvaluator`, `createRecruitingRoundInterviewQuestion`, `updateRecruitingRoundInterviewQuestion`, `deactivateRecruitingRoundInterviewQuestion`, `createRecruitingApplicationInterviewQuestion`, `updateRecruitingApplicationInterviewQuestion`, `deactivateRecruitingApplicationInterviewQuestion`, `createRecruitingApplicationDraft`, `createAnonymousRecruitingApplicationDraft`, `updateRecruitingApplicationDraft`, `updateAnonymousRecruitingApplication`, `submitRecruitingApplication`, `submitAnonymousRecruitingApplication`, `cancelRecruitingApplication`, `cancelAnonymousRecruitingApplication`, `decideRecruitingDocument`, `decideRecruitingFinal`, `prepareRecruitingRegistration`, `cancelRecruitingRegistration`, `confirmRecruitingRegistration`, `skipRecruitingInterview`, `requestRecruitingInterviewAvailability`, `submitRecruitingInterviewAvailability`, `confirmRecruitingInterviewSchedule`, `createRecruitingInterviewSession`, `updateRecruitingInterviewSession`, `deleteRecruitingInterviewSession`, `confirmRecruitingInterviewSchedules`, `submitRecruitingApplicationEvaluation`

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

원문 email, 이름, application key, Form access key, Form 답변, 평가 comment와 면접 질문은 포함하지 않는다.

## 후속 작업

- Form 시작·종료 기한 공개 UseCase가 생기면 Round 접수 기간과 Form window를 동기화한다.
- 익명 FormResponse를 로그인 회원에게 이전하는 공개 UseCase가 생기면 claim을 구현한다.
- Form schedule question과 응답 교집합은 GitHub Issue #1146 범위다.
- Thymeleaf HTML 메일 계약 강화와 확정 메일은 GitHub Issue #1147 범위다.
- 통합 모집 권한 조회 API는 policy engine 변경이 반영된 뒤 구현한다.
