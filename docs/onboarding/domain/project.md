# Project Domain

## 빠른 구조 다이어그램

### Entity 관계

`project` 도메인의 외부 도메인 참조는 Aggregate 직접 참조가 아니라 ID 참조로 유지한다. 예를 들어 `Project.gisuId`, `Project.chapterId`, `Project.productOwnerMemberId`, `Project.productOwnerSchoolId`, `ProjectApplicationForm.formId`, `ProjectApplication.formResponseId`, `ProjectMember.memberId`가 그 경계다.

```mermaid
classDiagram
direction LR

class Project {
  +Long id
  +Long gisuId
  +Long chapterId
  +ProjectStatus status
  +String name
  +String logoFileId
  +String thumbnailFileId
  +Long productOwnerMemberId
  +Long productOwnerSchoolId
  +Long creatorMemberId
  +createDraft()
  +updateBasicInfo()
  +transferOwnership()
  +submit()
  +publish()
  +complete()
  +abort()
}

class ProjectApplicationForm {
  +Long id
  +Long formId
  +create()
  +belongsTo()
}

class ProjectApplicationFormPolicy {
  +Long id
  +Long formSectionId
  +FormSectionType type
  +List allowedParts
  +createCommon()
  +createForParts()
  +updatePolicy()
  +canAccess()
}

class ProjectMatchingRound {
  +Long id
  +MatchingType type
  +MatchingPhase phase
  +Long chapterId
  +Instant startsAt
  +Instant endsAt
  +Instant decisionDeadline
  +Instant autoDecisionExecutedAt
  +create()
  +update()
  +executeAutoDecision()
  +isOpenAt()
  +validateIsMutableAt()
}

class ProjectApplication {
  +Long id
  +Long formResponseId
  +Long applicantMemberId
  +ProjectApplicationStatus status
  +Instant submittedAt
  +approve()
  +reject()
  +forceApprove()
  +forceReject()
  +applyAutoDecision()
  +cancel()
  +submit()
}

class ProjectMember {
  +Long id
  +Long memberId
  +ChallengerPart part
  +ProjectMemberStatus status
  +create()
  +createFromApplication()
  +dismiss()
  +withdraw()
}

class ProjectPartQuota {
  +Long id
  +ChallengerPart part
  +Long quota
  +Long lastEditedMemberId
  +create()
  +updateQuota()
}

Project "1" <-- "0..*" ProjectApplicationForm : project
ProjectApplicationForm "1" <-- "0..*" ProjectApplicationFormPolicy : applicationForm
ProjectApplicationForm "1" <-- "0..*" ProjectApplication : applicationForm
ProjectMatchingRound "1" <-- "0..*" ProjectApplication : appliedMatchingRound
Project "1" <-- "0..*" ProjectPartQuota : project
Project "1" <-- "0..*" ProjectMember : project
ProjectApplication "0..1" <-- "0..*" ProjectMember : application nullable
```

### 상태 전이와 핵심 Action

```mermaid
stateDiagram-v2
  [*] --> DRAFT: CreateDraftProjectUseCase.create
  DRAFT --> DRAFT: UpdateProjectUseCase.update
  DRAFT --> PENDING_REVIEW: SubmitProjectUseCase.submit
  PENDING_REVIEW --> IN_PROGRESS: PublishProjectUseCase.publish
  DRAFT --> [*]: DeleteProjectUseCase.delete
  PENDING_REVIEW --> [*]: DeleteProjectUseCase.delete
  DRAFT --> ABORTED: AbortProjectUseCase.abort
  PENDING_REVIEW --> ABORTED: AbortProjectUseCase.abort
  IN_PROGRESS --> ABORTED: AbortProjectUseCase.abort
  IN_PROGRESS --> COMPLETED: Project.complete
  DRAFT --> DRAFT: TransferProjectOwnershipUseCase.transfer
  PENDING_REVIEW --> PENDING_REVIEW: TransferProjectOwnershipUseCase.transfer
  IN_PROGRESS --> IN_PROGRESS: TransferProjectOwnershipUseCase.transfer
```

```mermaid
stateDiagram-v2
  [*] --> DRAFT: CreateDraftProjectApplicationUseCase.create
  DRAFT --> DRAFT: UpdateProjectApplicationDraftUseCase.update
  DRAFT --> SUBMITTED: SubmitProjectApplicationUseCase.submit
  DRAFT --> CANCELLED: CancelProjectApplicationUseCase.cancel
  SUBMITTED --> CANCELLED: CancelProjectApplicationUseCase.cancel
  SUBMITTED --> APPROVED: DecideApplicationUseCase.decide
  SUBMITTED --> REJECTED: DecideApplicationUseCase.decide
  APPROVED --> REJECTED: DecideApplicationUseCase.decide
  REJECTED --> APPROVED: DecideApplicationUseCase.decide
  SUBMITTED --> APPROVED: PublishProjectMatchingResultUseCase.publish
  SUBMITTED --> REJECTED: PublishProjectMatchingResultUseCase.publish
```

발표 시각이 있는 차수는 자동 선발에서 `PENDING_PUBLICATION` 멤버를 생성하고, 지원서 상태는 발표 작업에서 반영한다. 발표 시각이 없는 기존 차수는 자동 선발 시 지원서 상태도 즉시 반영한다.

### Command UseCase 지도

```mermaid
flowchart TB
  subgraph InAdapter["adapter/in"]
    ProjectCommandController["ProjectCommandController"]
    ProjectApplicationController["ProjectApplicationController"]
    ProjectApplicationFormController["ProjectApplicationFormController"]
    ProjectMatchingRoundController["ProjectMatchingRoundController"]
    MatchingRoundDeadlineHandler["MatchingRoundDeadlineHandler"]
    MatchingResultPublicationHandler["MatchingResultPublicationHandler"]
  end

  subgraph CommandService["application/service/command"]
    ProjectCommandService["ProjectCommandService"]
    ProjectApplicationCommandService["ProjectApplicationCommandService"]
    ProjectApplicationFormCommandService["ProjectApplicationFormCommandService"]
    ProjectPartQuotaCommandService["ProjectPartQuotaCommandService"]
    ProjectMemberCommandService["ProjectMemberCommandService"]
    ProjectMatchingRoundCommandService["ProjectMatchingRoundCommandService"]
    ProjectMatchingRoundFinalizationCommandService["ProjectMatchingRoundFinalizationCommandService"]
    ProjectMatchingResultPublicationCommandService["ProjectMatchingResultPublicationCommandService"]
  end

  subgraph UseCaseAction["port/in/command -> domain action"]
    ProjectLifecycle["Create/Update/Submit/Transfer/Publish/Complete/Delete/Abort Project<br/>Project.createDraft, updateBasicInfo, submit, publish, complete, abort"]
    ApplicationLifecycle["Create/Update/Submit/Cancel/Decide Application<br/>ProjectApplication.create, submit, cancel, approve, reject"]
    ApplicationFormUpsert["UpsertProjectApplicationFormUseCase.upsert<br/>Survey Form diff + ProjectApplicationFormPolicy sync"]
    QuotaMember["UpdatePartQuotas, AddProjectMember, RemoveProjectMember<br/>ProjectPartQuota.create/updateQuota, ProjectMember.create/dismiss"]
    MatchingRoundLifecycle["Create/Update/Delete MatchingRound<br/>ProjectMatchingRound.create/update + 선발·발표 예약"]
    MatchingRoundFinalize["AutoDecideProjectMatchingRoundUseCase.autoDecide<br/>선발·랜덤 매칭 + PENDING_PUBLICATION 멤버 생성"]
    MatchingResultPublish["PublishProjectMatchingResultUseCase.publish<br/>지원서 합불 반영 + ACTIVE로 변경 + 공개 완료 기록"]
  end

  ProjectCommandController --> ProjectCommandService
  ProjectCommandController --> ProjectPartQuotaCommandService
  ProjectCommandController --> ProjectMemberCommandService
  ProjectApplicationController --> ProjectApplicationCommandService
  ProjectApplicationFormController --> ProjectApplicationFormCommandService
  ProjectMatchingRoundController --> ProjectMatchingRoundCommandService
  ProjectMatchingRoundController --> ProjectMatchingRoundFinalizationCommandService
  MatchingRoundDeadlineHandler --> ProjectMatchingRoundFinalizationCommandService
  MatchingResultPublicationHandler --> ProjectMatchingResultPublicationCommandService

  ProjectCommandService --> ProjectLifecycle
  ProjectApplicationCommandService --> ApplicationLifecycle
  ProjectApplicationFormCommandService --> ApplicationFormUpsert
  ProjectPartQuotaCommandService --> QuotaMember
  ProjectMemberCommandService --> QuotaMember
  ProjectMatchingRoundCommandService --> MatchingRoundLifecycle
  ProjectMatchingRoundFinalizationCommandService --> MatchingRoundFinalize
  ProjectMatchingResultPublicationCommandService --> MatchingResultPublish

  ProjectLifecycle --> ProjectPorts["Load/SaveProject*, Load/SaveApplicationForm*, Load/SavePartQuota*, Load/SaveMember* Port"]
  ApplicationLifecycle --> ApplicationPorts["Load/SaveProjectApplication*, LoadMatchingRound, LoadPartQuota, LoadProjectMember Port"]
  ApplicationFormUpsert --> SurveyCommand["survey ManageForm/Section/Question/Option UseCase"]
  MatchingRoundFinalize --> MatchingPolicy["MatchingDecisionPolicy<br/>DesignerMatchingPolicy / DeveloperMatchingPolicy"]
```

### Query UseCase 지도

```mermaid
flowchart TB
  subgraph QueryController["adapter/in query"]
    ProjectQueryController["ProjectQueryController"]
    ProjectApplicationQueryController["ProjectApplicationQueryController"]
    ProjectApplicationFormControllerQ["ProjectApplicationFormController"]
    ProjectPermissionController["ProjectPermissionController"]
    ProjectStatisticsQueryController["ProjectStatisticsQueryController"]
    ProjectMatchingRoundControllerQ["ProjectMatchingRoundController"]
  end

  subgraph QueryService["application/service/query"]
    ProjectQueryService["ProjectQueryService<br/>GetProject, SearchProject, SearchManagedProject"]
    ProjectApplicationQueryService["ProjectApplicationQueryService<br/>GetMyApplications, GetApplicationDetail, SearchApplications"]
    ProjectApplicationFormQueryService["ProjectApplicationFormQueryService<br/>GetProjectApplicationForm"]
    ProjectMatchingRoundQueryService["ProjectMatchingRoundQueryService<br/>GetProjectMatchingRound"]
    ProjectMemberQueryService["ProjectMemberQueryService<br/>GetRandomMatchedProjectMember"]
    ProjectPermissionQueryService["ProjectPermissionQueryService<br/>GetProjectPermissions"]
    ProjectStatisticsQueryService["ProjectStatisticsQueryService<br/>GetProjectStatistics"]
  end

  ProjectQueryController --> ProjectQueryService
  ProjectQueryController --> ProjectMemberQueryService
  ProjectApplicationQueryController --> ProjectApplicationQueryService
  ProjectApplicationFormControllerQ --> ProjectApplicationFormQueryService
  ProjectPermissionController --> ProjectPermissionQueryService
  ProjectStatisticsQueryController --> ProjectStatisticsQueryService
  ProjectMatchingRoundControllerQ --> ProjectMatchingRoundQueryService

  ProjectQueryService --> ProjectReadPorts["LoadProject, LoadProjectMember, LoadProjectPartQuota Port"]
  ProjectApplicationQueryService --> ApplicationReadPorts["LoadProjectApplication, LoadApplicationForm, LoadPolicy Port"]
  ProjectApplicationFormQueryService --> FormReadPorts["LoadApplicationForm, LoadPolicy Port"]
  ProjectMatchingRoundQueryService --> RoundReadPorts["LoadProjectMatchingRound Port"]
  ProjectMemberQueryService --> MemberReadPorts["LoadProjectMember Port"]
  ProjectPermissionQueryService --> PermissionEval["ProjectPermissionEvaluator"]
  ProjectStatisticsQueryService --> StatisticsPort["LoadProjectStatistics Port"]

  ProjectReadPorts --> CrossDomainQuery["storage/member/challenger/survey/organization 공개 Query UseCase로 응답 조립"]
  ApplicationReadPorts --> CrossDomainQuery
  FormReadPorts --> CrossDomainQuery
  StatisticsPort --> CrossDomainQuery
```

## 역할

`project` 도메인은 프로젝트 생성, 제출, 공개, 팀원 관리, 지원서, 지원 폼, 매칭 차수와 자동 선발 정책을 관리한다.

## 책임

- 프로젝트 초안 작성부터 공개까지 상태 전이를 관리한다. `ProjectSubmissionCommandService`는 일반 PM 제출을 승인대기로, 해당 범위의 운영진 제출을 지원 폼과 함께 즉시 공개한다. 제출 API는 실제 처리 상태를 반환하며, 자동 공개 실패 시 초안 상태와 제출 시각을 롤백한다.
- 프로젝트 PO, Sub-PO, 팀원을 관리한다.
- 지원 폼과 지원서를 생성, 임시저장, 제출, 평가한다.
- 매칭 차수와 파트별 정원, 자동 선발을 관리한다.

## 지원서 합/불 결정과 자동 선발 후보

PM은 `PATCH /api/v1/projects/{projectId}/applications/{applicationId}/decision`으로 지원서 상태를 바꾼다. 요청 DTO의 `ApplicationDecisionStatus`는 `APPROVED`, `REJECTED`, `SUBMITTED` 세 값을 받는다. `SUBMITTED`는 이미 내린 합격·불합격을 거두고 대기(미판정)로 되돌리는 입력이며, 지원 현황 화면이 "대기"로 보여주는 값과 같다.

세 값 모두 같은 시간 창에서만 허용된다. 지원 마감(`endsAt`) 이후부터 결정 마감(`decisionDeadline`) 전까지이며, 지원 기간 중이면 `PROJECT_MATCHING_ROUND_NOT_ENDED`, 결정 마감 후면 `PROJECT_MATCHING_ROUND_LOCKED`를 반환한다. 판정할 수 있는 사람은 담당 PM, 프로젝트 기수의 총괄·부총괄, 해당 기수·지부의 지부장, 최고관리자이며 규칙은 `ProjectApplicationDecisionPolicy` 한 곳에 있다. 최고관리자도 같은 시간 제한을 받는다. URL의 `projectId`가 지원서의 프로젝트와 다르면 `PROJECT_APPLICATION_NOT_FOUND` 404를 반환한다. 출발 상태는 `SUBMITTED`, `APPROVED`, `REJECTED`만 가능하고 `DRAFT`, `CANCELLED`에서는 `PROJECT_APPLICATION_DECISION_INVALID_TRANSITION`이다.

값별 추가 검증은 다음과 같다.

- `APPROVED`: 같은 기수에 이미 배정됐거나 다른 합격 지원서가 있으면 `PROJECT_APPLICATION_APPROVAL_CONFLICT` 409를 반환한다. 잔여 정원은 `파트별 TO - 기존 ACTIVE 및 PENDING_PUBLICATION 멤버 수 - 현재 차수의 같은 프로젝트/파트 APPROVED 수`로 계산하며, 초과하면 `PROJECT_APPLICATION_QUOTA_EXCEEDED` 409를 반환한다.
- `REJECTED`: 추가 검증이 없다. 합격자가 최소 선발 인원보다 적어져도 막지 않는다. 부족분은 결정 마감 시 자동 선발이 채운다.
- `SUBMITTED`: 같은 (프로젝트, 차수, 지원자)에 다른 활성(`DRAFT`/`SUBMITTED`) 지원서가 있으면 `PROJECT_APPLICATION_ALREADY_EXISTS` 409를 반환한다. 활성 지원서는 partial unique index로 하나만 허용되기 때문이다.

### 결정 마감 시 자동 선발

결정 마감이 지나면 자동 선발(`ProjectMatchingRoundFinalizationCommandService.autoDecide`)이 프로젝트·파트별로 다음 순서로 최종 합격자를 정한다. 알고리즘은 `MatchingDecisionPolicy.decideAutomatically`에 있다.

1. 기존 `APPROVED` 지원자는 그대로 합격 유지.
2. 합격자 수가 최소 선발 인원보다 적으면 `SUBMITTED`(대기·미판정) 풀에서 부족분만큼 무작위 합격.
3. 그래도 부족하면 `REJECTED` 풀에서 무작위 합격. 이 경우 PM의 불합격 결정을 override한다.
4. 합격자로 뽑히지 않은 `SUBMITTED`와 `REJECTED`는 모두 최종 `REJECTED`.

최소 선발 인원 규칙은 매칭 종류별로 다르다. 지원자 수는 `SUBMITTED`, `APPROVED`, `REJECTED`를 모두 센다.
두 매칭 모두 잔여 모집 정원(TO)을 기준으로 하며, 잔여 TO가 없으면 추가 선발하지 않는다. 잔여 TO가 있을 때의 규칙은 다음과 같다.

- `PLAN_DESIGN`: 지원자가 2명 이상이면 최소 1명. 지원자가 1명 이하이면 선택 의무 없음.
- `PLAN_DEVELOPER`: 지원자가 남은 TO 이상이면 최소 `ceil(TO * 0.5)`명, 지원자가 TO의 50% 초과 100% 미만이면 최소 `ceil(TO * 0.25)`명, 지원자가 TO의 50% 이하면 의무 없음.

## 매칭 결과 발표

1~3차는 결정 마감 후 기본 1분 뒤 자동 선발하고, 랜덤 매칭은 같은 지부·유형의 3차 결과 공개 후 실행한다. 선발된 팀원은 `PENDING_PUBLICATION`으로 저장하며 지원서에는 PM의 마지막 결정값을 유지한다. 발표 시각에 팀원을 `ACTIVE`로 변경하고 지원서 합불과 `resultPublishedAt`을 함께 저장한다.

일반 팀원 조회와 인원수는 `ACTIVE`, 내부 정원 계산과 중복 선발 검사는 `ACTIVE`와 `PENDING_PUBLICATION`을 기준으로 한다. 발표 전에는 지원자에게 합불 결과를 공개하지 않는다. 발표 시각이 없는 기존 차수는 기존 처리 방식을 유지한다.

랜덤 매칭 조정 기간의 배정·해제는 [운영진 수동 배정·매칭 해제](../../guides/project-manual-matching.md)를 참고한다.

자동 선발·랜덤 매칭·발표의 상세 흐름은 [매칭 자동 선발과 랜덤 매칭·결과 발표](../project/plan-developer-third-auto-assignment.md)를 참고한다.

## 지원 폼 수정과 제출된 답변

PM은 `PUT /api/v1/projects/{projectId}/application-form`으로 지원 폼 전체를 다시 저장한다. 모집 중(IN_PROGRESS)이라도 지부에 열린 매칭 차수가 없으면 수정할 수 있다. 모집 중 수정은 질문을 새 버전으로 갈라서(원본 비활성) 이미 제출된 답변이 옛 질문에 그대로 남게 한다.

섹션을 본문에서 빼면 섹션과 그 안의 질문·선택지·답변을 함께 지운다. 그 섹션에 제출 완료된 답변이 있으면 서버가 바로 지우지 않고 `PROJECT_APPLICATION_FORM_SECTION_HAS_ANSWERS`(PROJECT-0026, 409)를 반환하며, 메시지에 섹션명과 답변한 지원자 수를 담는다. 클라이언트는 이 메시지로 PM에게 경고한 뒤 `confirmDeleteAnsweredSections: true`를 붙여 다시 요청하고, 그때 답변까지 삭제한다. 답변이 없는 섹션은 확인 없이 삭제한다.

제출된 지원서 상세(`GET /api/v1/projects/{projectId}/applications/{applicationId}`)는 제출 당시 답변이 달린 질문 기준으로 폼 구조를 만들고, 현재 섹션 파트 정책으로 다시 가리지 않는다. 섹션 정책을 나중에 바꿔도(예: 디자인 전용 → 개발 전용) 이미 제출한 지원자의 답변은 그대로 보인다. 새 지원서를 쓰는 화면만 현재 정책대로 섹션을 가린다.

## 상세 문서

- [매칭 자동 선발과 랜덤 매칭·결과 발표](../project/plan-developer-third-auto-assignment.md)

## 경계

프로젝트 참여자의 회원·챌린저·조직 정보는 다른 도메인에서 온다. project는 ID를 보관하고, 조회 응답 조립 시 필요한 정보만 공개 UseCase로 가져온다.

## UX Writing Notes

프로젝트는 상태 전이가 많으므로 `현재 상태에서는 할 수 없는 작업이에요. 프로젝트 상태를 확인해주세요`처럼 상태 확인을 안내한다. 내부 상태값은 운영자가 식별해야 하는 경우에만 노출한다.

## 중앙 확정 인원 기반 TO 수정

TO 수정은 최고관리자의 전체 기수·전 지부, 총괄·부총괄의 소속 기수·전 지부, 지부장의 소속 기수·소속 지부에서 가능하다. 중앙 일반 운영진은 소속 기수 조회만 가능하다. 가입 인원 대신 기수·지부·파트별 중앙 확정 인원을 사용하며, 별도 등록·수정 API는 제공하지 않는다. 등록 SQL과 기간 경계는 [운영 절차](../../runbooks/project-matching-population.md)를 따른다.

최초 배정·각 차수 선발·랜덤 매칭 기간에 증감할 수 있고 지원 기간과 최종 종료 후에는 잠근다. 합계 상한은 승인완료 프로젝트 전체를 기준으로 검사하며, 최소 TO에는 기존 매칭 인원과 자동 선발 전 합격 인원을 중복 없이 포함한다. 기존 지원 내역은 유지한다.
