# NOTIFICATION KNOWLEDGE

## OVERVIEW

`notification` owns FCM tokens/topics/outbox, email sending, event listeners, and notification schedulers. 2026-11-04 운영 알림(Discord 전송) 기능 제거.

알림 공개 계약과 제품별 연동의 분리 방향은 [ADR 032](../../../../../../../../docs/adr/032-notification-gradle-module-extraction.md)를 참고한다.

## STRUCTURE

```text
notification/
├── domain/                         # notification token/outbox models and exceptions
├── application/port/in             # FCM, email UseCases
├── application/port/out            # external and persistence ports
├── application/service             # FCM, outbox, topic, email services
├── application/service/evaluator   # audience/permission helpers
├── adapter/in/aop                  # notification-related aspects
├── adapter/in/event                # domain event listeners
├── adapter/in/scheduler            # outbox/scheduled delivery
├── adapter/in/web                  # FCM controller
└── adapter/out                     # external senders and persistence adapters
```

## WHERE TO LOOK

| Task | Location | Notes |
|------|----------|-------|
| FCM API | `adapter/in/web/FcmController.java` | token/topic surface |
| FCM sending | `FcmService.java`, `FcmOutboxService.java` | direct and outbox delivery |
| Audience | `FcmAudienceService.java` | target expansion |
| Email | `SendEmailService.java`, `adapter/out/external/{ses,smtp,log}/*EmailAdapter.java` | `app.notification.email.provider` picks one; `log` is the local default and sends nothing |
| Persistence | `adapter/out/persistentce` | current persistence adapter package name |

## CONVENTIONS

- External delivery should go through ports/adapters; services should not know provider HTTP details.
- Outbox writes and sends must stay idempotency-aware.
- Avoid logging tokens, provider credentials, or raw message payload secrets.
- Event listeners should keep event handling thin and delegate to UseCases.
- Scheduler retries need bounded failure handling and observable outcomes.
- Keep FCM token ownership tied to member identity from trusted server context.

## ANTI-PATTERNS

- Do not send provider requests directly from controllers or event DTOs.
- Do not drop failed notifications silently.
- Do not make topic membership updates depend only on client-provided member IDs.
- Do not rename `persistentce` casually; it is an existing package path and requires coordinated refactor.
