# ADR 032. Notification 공개 계약을 Gradle 모듈로 분리

- **상태** 채택. 1차 목표는 공통 알림의 공개 계약을 분리하는 것이다.
- **날짜** 2026-12-01

## 맥락과 문제

여러 목적팀이 같은 알림 발송 계약을 사용한다. 현재 `CommunityAlarmEventListener`와 `InquiryAlarmEventListener`는 제품별 수신 조건과 메시지를 정하면서 공통 `notification` 패키지에 있다.
이 경로의 `CODEOWNERS` 규칙은 커뮤니티 음소거 조건처럼 제품 정책만 바꿀 때도 공통 알림 담당자를 리뷰 요청 대상으로 지정한다.
[서버 CODEOWNERS](../../.github/CODEOWNERS) · [리뷰 규칙 도입 PR #1530](https://github.com/UMC-PRODUCT/umc-product-server/pull/1530)

10월에는 기존 계약으로 제품 알림을 연동할 수 있어 공개 계약 분리의 우선순위를 낮췄다. 11월 25일 Android 공지 QA에서 OS가 표시한 푸시 일부가 앱 보관함에 남지 않았고, 배포를 앞두고 오퍼팀의 첫 적용 범위와 Platform의 공통 이력 저장·조회 기능 인계 범위를 다시 논의했다.
이 조율을 계기로 목적팀과 Platform의 책임을 코드 배치, 컴파일 의존성과 리뷰 경로에 반영하는 작업을 재개한다.

## 결정

공통 알림의 공개 계약을 `:notification-api`로 분리한다. 제품별 연동 코드와 공통 전달 구현은 `:monolith`에 두고 두 영역에서 `:notification-api`를 사용한다. 계약 모듈은 `:monolith`에 의존하지 않는다.

| 경계 | 책임 | 의존 규칙 |
| --- | --- | --- |
| 목적팀의 제품 연동 | 발송 시점·대상·문구·딥링크 결정, 제품 이벤트 처리, 발송 요청 구성과 테스트 | 알림 발송에는 공개 계약만 사용한다. 공통 구현을 직접 참조하면 ArchUnit 검사에 실패한다. |
| Platform/Messaging의 공개 계약 | 목적팀이 쓰는 발송 UseCase와 시그니처에 필요한 요청·응답 타입을 제공 | 필요한 공용 타입을 사용하며 독립적으로 컴파일한다. |
| Platform/Messaging의 공통 구현 | 요청 접수, 대상·토큰 해석, 채널 전달과 실패 처리 | 공개 계약을 구현하며 필요한 도메인 조회 계약과 공통 기반을 사용한다. |

`CODEOWNERS`의 리뷰 경로는 제품 정책과 연동의 소유 팀, 공통 계약과 구현을 담당하는 Platform/Messaging의 소유 범위에 맞춘다. `:app`은 공개 계약과 `:monolith`를 같은 실행 JAR에 포함한다.

## 검토한 대안

**같은 `:monolith` 안에서 ArchUnit과 기존 `CODEOWNERS`를 함께 사용한다.** 파일 이동을 줄이면서 ArchUnit으로 제품 코드의 공통 구현 참조를 CI에서 검출할 수 있다.
ArchUnit은 컴파일된 클래스를 검사한다. 제품 코드와 공통 구현이 같은 소스 세트에 있는 동안 컴파일러는 접근 가능한 구현 타입의 참조를 허용한다. 금지된 참조가 들어가면 아키텍처 테스트에서 실패한다.
[ArchUnit 공식 가이드](https://www.archunit.org/userguide/html/000_Index.html#_introduction)

기존 `CODEOWNERS`는 변경 파일의 경로를 기준으로 리뷰어를 지정한다. 제품별 리스너가 공통 `notification`에 있으면 ArchUnit을 적용한 뒤에도 같은 경로 규칙이 적용된다.
이 대안에서는 공개 계약을 `:monolith`와 독립적으로 컴파일할 수 없다. 1차 적용에서는 계약을 모듈로 분리해 공개 타입과 그 의존성을 명시하고, 제품 코드의 구현 직접 참조는 ArchUnit으로 검사한다. 제품별 리뷰 요청은 연동 코드의 소유 경로와 `CODEOWNERS`를 맞춰 해결한다.
[서버 CODEOWNERS](../../.github/CODEOWNERS) · [GitHub 코드 소유자 문서](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/about-code-owners#about-code-owners)

## 영향과 트레이드오프

- 목적팀은 공개 계약을 기준으로 연동을 개발하고 자신이 소유한 정책 변경을 검토한다. Platform/Messaging은 여러 목적팀에 영향을 줄 수 있는 공통 계약과 전달 구현의 변경을 검토한다.
- 공개 타입의 의존을 정리하고 새 계약 모듈의 리뷰 경로와 실행 JAR 조립을 확인해야 한다. 제품 코드와 공통 구현은 같은 `:monolith`에서 컴파일되므로 구현 직접 참조 제한은 CI의 ArchUnit 검사에 의존한다.
- 기존 Spring 애플리케이션 안에서 이행하며 발송 접수 트랜잭션, Outbox 이벤트 계약과 재시도 의미를 보존한다.
  공통 Outbox 기반을 변경할 때는 Messaging과 영향을 받는 도메인이 함께 검토한다. [Transactional Outbox ADR](019-introduce-transactional-event-outbox.md)
- 알림 보관함의 구현과 SLO는 별도 작업에서 다룬다.

## 이행과 검증

### 1차 이행안

1. **공개 계약과 필요한 타입을 추출한다.** `NoticeService`가 사용하는 `RequestFcmNotificationUseCase`와 시그니처의 `RequestFcmNotificationCommand`, `FcmNotificationRequestInfo`가 대표 후보다.
   `ChallengerPart`는 기존 `:shared`에서 가져온다. `NoticeTargetInfo`를 노출하는 기존 직접 발송 계약의 포함 여부는 검토 중이다.
   [Form 공개 계약 분리 PR #1592](https://github.com/UMC-PRODUCT/umc-product-server/pull/1592) · [공용 타입 분리 PR #1370](https://github.com/UMC-PRODUCT/umc-product-server/pull/1370)
2. **제품 연동의 구현 직접 참조를 검사한다.** 공개 계약을 사용하는 제품 소비자에 대해 ArchUnit 규칙을 적용한다.
   [Form 공개 계약 경계 테스트](../../monolith/src/test/java/com/umc/product/form/architecture/FormPublicContractArchTest.java)
3. **앱 조립 설정과 리뷰 경로를 반영한다.** `:app`의 실행 JAR에 계약 타입과 `:monolith` 구현이 포함되게 하고, 새 `notification-api/` 경로를 Platform/Messaging 담당에 연결한다.

정확한 공개 타입 목록과 `CODEOWNERS` 세부 규칙은 검토 중이다. 제품 연동과 테스트의 실제 소유 경로 및 적용 시점도 별도로 정한다. 커뮤니티 연동은 현재 `notification` 패키지 참조를 금지하는 검사와 맞는 위치 및 허용 범위를 확인한다. [커뮤니티 아키텍처 검사](../../monolith/src/test/java/com/umc/product/community/architecture/CommunityThreadArchitectureTest.java)

### 검증 계획

- `:notification-api`가 `:monolith` 없이 컴파일되고, 제품 호출자가 공개 타입을 통해 기존 발송 요청을 만들 수 있는지 확인한다.
- 제품 코드에 공통 구현 직접 참조를 추가했을 때 ArchUnit 테스트가 실패하는지 확인한다.
- `CODEOWNERS` 적용 후 공개 계약 변경이 Platform/Messaging에 연결되는지 확인한다. 제품 연동을 옮긴 뒤에는 제품 정책만 바꾸는 PR의 리뷰가 해당 목적팀에 요청되는지 확인한다.
- 실행 JAR에 공개 계약이 포함되고 조립된 Spring 컨텍스트에서 공개 계약으로 알림 구현 빈을 사용할 수 있는지 확인한다. [ApplicationAssemblyTest](../../app/src/test/java/com/umc/product/app/ApplicationAssemblyTest.java)
- 대표 공지 경로에서 공지 저장과 Outbox 접수가 함께 커밋·롤백되는지, 기존 FCM 발송·재시도 동작이 유지되는지 확인한다. 이행 완료 시 `./gradlew check`를 실행한다.

**관찰 결과** 미검증.

## 관련 링크

- [Notification 도메인 온보딩](../onboarding/domain/notification.md)
- [공지 보관함 첫 적용 PR #1617](https://github.com/UMC-PRODUCT/umc-product-server/pull/1617)
