# SEED/TEST UTILITY KNOWLEDGE

## OVERVIEW

`test` is production code for seed/test utility endpoints and scenario data setup; it is not the JUnit test tree.

## STRUCTURE

```text
test/
├── dto/                            # seed request/response DTOs
├── domain/roster                   # pure QA roster, account plan, rehearsal cast (no IO)
├── domain/startingline             # pure starting-line rules (next step per PO and per chapter, quota apportionment, designer seats, round schedule)
├── domain/rehearsal                # pure matching rehearsal rules (snapshot, bot planners, round advance, round board, no IO)
├── domain/exception                # SeedErrorCode (SEED-xxxx), SeedRehearsalException
├── application/port/in             # seed UseCases
├── application/port/out            # cleanup/persistence ports
├── application/service             # member/challenger/project/curriculum/notice seed flows, SeedFailureCode
├── application/service/qa          # /test/seed/qa steps, one runner per QaSeedStep
├── application/service/rehearsal   # starting line, round board, round summary, bots, round advance
├── adapter/in/web                  # seed/test controllers, QA console page
├── adapter/in/runner               # bulk seed runner
├── adapter/out/persistence         # seed cleanup and rehearsal native-SQL adapters
└── adapter/out/resource            # committed QA CSV loader (roster, standalone accounts, system roles)
```

## WHERE TO LOOK

| Task | Location | Notes |
|------|----------|-------|
| Seed API | `adapter/in/web/SeedController.java` | scenario seed surface |
| Test API | `adapter/in/web/TestController.java` | utility/test endpoint surface |
| QA seeds | `application/service/qa/*Step.java`, `QaSeedOrchestrator.java`, `domain/roster/*`, `resources/seed/qa/*.csv` | `/test/seed/qa`: committed 11th-gen roster, standalone accounts, and system-role grants -> accounts and per-domain QA data, one step per transaction |
| Matching rehearsal | `application/service/rehearsal/*`, `domain/startingline/*`, `domain/rehearsal/*` | `/test/seed/matching/rounds/{id}/summary`, `bot-applications`, `bot-decisions`: `RoundSnapshotReader` -> pure planner -> operational UseCases |
| Starting line | `StartingLineSeedService.java`, `domain/startingline/StartingLineStep.java`, `ChapterStep.java`, `MatchingSchedule.java`, `FinishedDesignMatchingPersistenceAdapter.java` | `/test/seed/projects/starting-line`: each PO converges to a published project via `StartingLineStep`; a chapter whose projects are all published then converges via `ChapterStep`: `INSERT_DESIGN_ROUNDS` (finished design rounds by test SQL, so no live timers) -> `PLACE_DESIGNERS` (ACTIVE members by test SQL) -> `REGISTER_DEVELOPER_ROUNDS` (operational `saveAll`). Rounds come only after every project is published because a started round locks TO edits (PROJECT-0250) |
| Round board and QA console | `MatchingRoundBoardController.java`, `RoundBoardQueryService.java`, `domain/rehearsal/RoundBoard.java`, `QaConsoleController.java`, `resources/test-console/index.html` | `GET /test/seed/matching/rounds`: active-gisu rounds by chapter and track with `nextStep` (what `advance` accepts now), `blockedReason` (why `nextStep` is null), and `waitUntil` (when the scheduler should finish). `GET /test/console` serves the HTML that drives the rehearsal through these APIs; it stays out of `static/` so prod never serves it |
| Matching round advance | `MatchingRoundAdvanceController.java`, `rehearsal/MatchingRoundAdvanceService.java`, `domain/rehearsal/AdvancePlanner.java`, `AdvanceStep.java` | `/test/seed/matching/rounds/{id}/advance`: rewrite round times by test SQL, then resync timers; the real scheduler runs auto-decide and publication |
| Recruiting submit load seed | `RecruitingSubmitSeedController.java`, `RecruitingSubmitSeedService.java` | `POST /test/seed/recruiting/submit-spike` (SEED-008): new school + N applicant members + SUPER_ADMIN staff, then season -> regular round -> application form -> OPEN through the operational recruiting UseCases. Document period is [now - openedSecondsBefore, now + deadlineSeconds), counted after members are created (bcrypt dominates seed time). Returns noticeId, memberIds, deadline, question/option IDs read from the applicant form view, and `exampleSubmitBody`. Used by `loadtest/scripts/prepare-recruiting-submit-data.sh` and k6 `spike/recruiting-submit` |
| Member/challenger seeds | `MemberSeedService.java`, `ChallengerSeedService.java` | member/challenger setup |
| Curriculum seeds | `CurriculumSeedService.java` | curriculum/workbook setup |
| Notice seeds | `NoticeSeedService.java` | notice setup |
| Cleanup | `ProjectSeedDataCleanupService.java`, `ProjectSeedDataCleanupPersistenceAdapter.java` | seed data cleanup |

## CONVENTIONS

- Treat this package as privileged utility code; check profile/security expectations before exposing endpoints.
- Seed services should create data through application/domain paths where possible, not by bypassing invariants.
- Scenario data must be deterministic enough for repeatable QA and local setup.
- Cleanup should target only seed-owned data and avoid deleting user-created production-like data.
- Cross-domain seed flows should document ordering assumptions in service names or tests.

## ANTI-PATTERNS

- Do not put JUnit test helpers under this production package.
- Do not expose seed endpoints broadly without checking `SecurityPathConfig` and profile conditions.
- Do not create invalid domain objects to make scenario setup faster.
- Do not run cleanup by broad table truncation from this package.
