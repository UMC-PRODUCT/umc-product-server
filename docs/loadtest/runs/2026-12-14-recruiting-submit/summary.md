# recruiting-submit

> 한 줄 요약 (before): 회원 600명, 마감 전후 60초 spike(최고 출발 18 req/s)에서 5xx 0, 중복 0, 롤백 누수 0, 남은 DRAFT 0.
> 마감 전에 출발한 요청은 모두 저장됐다. 마감~마감+30초에 첫 요청을 보낸 270명은 유예가 없어 전원 `RECRUITING-0332`로 거절됐고,
> 계획 기준(마감+30초 전 첫 요청 = 저장)으로는 누락 270. `RECRUITING-0322`는 0건. 제출 p95 98ms, 서버 포화 없음.
>
> 한 줄 요약 (after): 같은 조건에서 누락 0(마감+30초 전 첫 요청 590명 모두 저장), 중복 0, 롤백 누수 0, 5xx 0, 예상 밖 4xx 0.
> `RECRUITING-0332`는 마감+30초 뒤 출발한 15건뿐. 연타는 `RECRUITING-0334` 14건·`0301` 149건으로 돌아갔다. 제출 p95 110ms, 서버 포화 없음.

이 기록은 같은 시나리오의 전/후 비교용이다. **before**는 변경 전 코드의 기준값이고, **after** 칸은 제출 흐름(30초 유예,
try-lock, 요청 시각 저장)을 바꾼 뒤 같은 조건으로 채운다. 산출물은 `before/`, `after/` 폴더에 나눠 둔다.

## 가설 — 실행 전에 쓴다

- 확인하려는 것: 지금 제출 코드(30초 유예 없음, try-lock 없음, advisory lock `lock_timeout` 3초)가 마감 직전 몰림에서
  "누락 0, 중복 0"을 지키는지, 그리고 바꾸기 전 기준값(상태별 건수, p95, 409 비율, Hikari·Tomcat 포화)이 얼마인지.
- 예상:
  - 중복 0: (회차, 회원) 유니크 제약과 회원 advisory lock이 있으므로 겹쳐 누르기에서도 지원서는 1건이다.
    나중 요청은 락을 기다렸다가 `RECRUITING-0301`, 3초 넘게 기다리면 `RECRUITING-0322`.
  - 누락: 마감 전에 출발한 요청은 모두 저장된다. 마감~마감+30초에 출발한 요청은 유예가 없어 `RECRUITING-0332`로 거절되므로
    계획 기준(마감+30초 전 첫 요청 = 저장)으로는 그만큼 "누락"으로 잡힌다. 이것이 유예 도입 전 기준값이다.
  - 롤백 누수 0, 남은 DRAFT 0: 제출이 한 트랜잭션이라 실패해도 form 응답이 남지 않는다.
  - 로컬 노트북 1대, 최고 9 iter/s 수준에서는 Hikari pending이 거의 0이고 p95는 수백 ms 안쪽이다.

## 환경 — 날짜·커밋 외 직접 기입

| 항목 | before | after |
|---|---|---|
| 날짜 | 2026-12-14 | 2026-12-14 |
| 커밋 | 5f11017c (제출 흐름 코드는 d8d24153과 같음) | 3e993326 (제출 흐름 변경 6커밋 뒤) |
| 앱 이미지 | `./gradlew :app:bootJar`로 만든 `app/build/libs/app.jar`를 `java -jar`로 실행 (OpenJDK 22.0.2) | 같음 |
| SUT / DB 스펙 | 로컬 노트북 1대 (Apple M3 Pro 11코어, 메모리 18GB), 앱 1개, `local` 프로필, Hikari 최대 10, Tomcat 최대 200, API rate limit 켜짐, P6Spy 로그 끔(`P6SPY_ENABLE_LOGGING=false`). DB는 Docker `umc-postgis-local:18`(PostGIS 18, 기본 설정), 실행마다 새 컨테이너 | 같음 |
| 부하 도구 | k6 v2.3.0 + `k6/x/monotonic` (xk6로 빌드, `loadtest/k6/README.md`), 같은 노트북 | 같음 |
| 시딩 | SEED-008, 회원 600명, `deadlineSeconds=120` (시딩 34초). 웹 파트 하나, 공통 섹션(필수 단답·필수 단일 선택·선택 체크박스) + 웹 섹션(필수 장문), 면접 없음 | 같음 |
| 부하 모양 | spike: 마감 40초 전 시작, 10초 급등(최고 9 iter/s), 마감 30초 전~마감 30초 뒤 유지, 30초 회복. 회원 = iteration 번호, 회원당 첫 요청 1번. 113명(19%)이 2~3번 겹쳐 보냄(0~300ms), 47명(8%)이 첫 요청을 50ms 타임아웃 | 같음 (같은 회원 번호 규칙) |
| 실행 명령 | 아래 | 아래 + `RECRUITING_ALLOWED_4XX_CODES=RECRUITING-0301,RECRUITING-0334` |

```bash
# 앱: verify 스킬 스크립트의 app.env에 APP_SEED_ENABLED=true, P6SPY_ENABLE_LOGGING=false를 더해 새 DB로 up
# 실행 (저장소 루트, 포트는 up 출력값)
K6_BIN=<monotonic 확장 k6> \
SUT_URL=http://127.0.0.1:<api> MANAGEMENT_URL=http://127.0.0.1:<management> \
DATABASE_URL=postgresql://verify:verify@127.0.0.1:<db>/umc_product \
RECRUITING_MEMBER_COUNT=600 RECRUITING_DEADLINE_SECONDS=120 \
loadtest/scripts/run-recruiting-submit.sh
```

after도 앱을 새 DB로 다시 띄운 직후 같은 명령 한 번으로 잰다(JIT·캐시가 식은 상태가 같아야 spike를 비교할 수 있다).
before 전에는 작은 리허설(회원 60명)을 다른 인스턴스에서 한 번 돌려 하네스만 확인했다. 기준값은 리허설과 다른 새 인스턴스에서 쟀다.

## 결과 — k6 요약 + 핵심 수치

산출물: `before/report.md`(요약), `before/report.json`, `before/consistency.txt`(정합성 SQL 출력), `before/conditions.json`,
`before/short-timeout-checks.txt`. 요청별 기록(`requests.jsonl`), 시드(`seed.json`), k6 원본 요약(`summary.json`·`k6-summary.txt`)은
수천 줄이라 커밋하지 않았다. `loadtest/scripts/run-recruiting-submit.sh`를 같은 조건으로 돌리면 `loadtest/k6/out/recruiting-submit/<시각>/`에 다시 생긴다.

### 상태별 (제출 요청 768건)

| 구분 | before | after |
|---|---|---|
| 201 | 304 | 565 |
| 409 `RECRUITING-0301` (이미 지원) | 77 | 149 |
| 409 `RECRUITING-0332` (마감) | 371 (마감~+30초 355, +30초 뒤 16) | 15 (전부 +30초 뒤) |
| 409 `RECRUITING-0322` (락 대기 초과) | 0 | 0 |
| 409 `RECRUITING-0334` (제출 처리 중) | 없던 코드 | 14 |
| 그 밖의 4xx | 0 | 0 |
| 5xx | 0 | 0 |
| 클라이언트 타임아웃 (50ms, k6 1050) | 16 | 25 |
| 409 비율 (409 / 제출 요청) | 58.3% | 23.2% |

### 마감 기준 구간별

| 구간 (첫 요청 출발) | 회원 | before 결과 | after |
|---|---|---|---|
| 마감 전 | 319 | 319명 모두 저장 (201 304 + 타임아웃이었지만 저장 15) | 320명 모두 저장 |
| 마감 ~ 마감+30초 | 270 | 270명 모두 `RECRUITING-0332`, 저장 0 | 270명 모두 저장 |
| 마감+30초 뒤 | 11 | 모두 `RECRUITING-0332` (정상 거절) | 10명, 모두 `RECRUITING-0332` (정상 거절) |

### 겹쳐 누르기 (113명, 추가 요청 168건)

- 마감 전 회원의 추가 요청은 `RECRUITING-0301` 75건, 201 2건. 201 2건은 두 번째 요청이 첫 요청보다 먼저 끝난 경우로, 그때 첫 요청이 `RECRUITING-0301`을 받았고 지원서는 1건이다.
- 마감 뒤 회원의 추가 요청은 모두 `RECRUITING-0332`(91건).
- 락을 3초 넘게 기다린 요청(`RECRUITING-0322`)은 없었다. 겹친 요청 간격이 0~300ms이고 제출이 100ms 안팎이라 락 대기가 짧다.

### 지연·처리량

| 지표 | before | after | 판정 |
|---|---|---|---|
| 제출 p50 / p95 / p99 / max (응답 받은 752건, after 743건) | 36 / 98 / 121 / 362 ms | 49 / 110 / 136 / 312 ms | 기록만 (목표 없음) |
| 201 p95 / p99 | 115 / 131 ms | 114 / 144 ms | |
| 409 p95 / p99 | 42 / 58 ms | 38 / 60 ms | |
| k6 `recruiting_submit_duration` p95 | 96.7 ms | 110.0 ms | |
| 출발 RPS 최고 / 평균 (제출만, 72초) | 18 / 10.7 | 17 / 10.7 | |
| k6 전체 `http_reqs` | 1384 (setup 토큰 발급 600 포함) | 1393 (같음) | |
| 5xx (`recruiting_submit_5xx`) | 0 | 0 | 0 ✓ |
| 마감+30초 전 예상 밖 4xx (`recruiting_submit_unexpected_4xx`) | 355 (전부 `RECRUITING-0332`) | 0 | before ✗ (유예 없음) → after ✓ |

### 정합성 SQL (`loadtest/scripts/recruiting-submit-consistency.sql`)

| # | 확인 | before | after | 기준 |
|---|---|---|---|---|
| 1 | 마감+30초 전 첫 요청을 보낸 회원(589) 중 SUBMITTED 지원서가 없는 회원 (누락) | **270 (FAIL)**, 전부 마감~+30초 출발. 마감 전 출발 누락 0 | 0 (PASS), 590명 모두 저장 | 0 |
| 2 | SUBMITTED 지원서 수 | 319 | 590 | 참고 |
| 2a | 201을 못 받았지만 저장된 회원 (짧은 타임아웃) | 15 | 25 | 참고 |
| 3 | (회차, 회원) 중복 | 0 | 0 | 0 |
| 4 | 이 양식에 form 응답이 2개 이상인 회원 | 0 | 0 | 0 |
| 5 | 답이 하나도 없는 지원서 | 0 | 0 | 0 |
| 6 | 남은 DRAFT 지원서 | 0 | 0 | 0 |
| 7 | 지원서가 가리키지 않는 form 응답 (롤백 누수) | 0 | 0 | 0 |
| 8 | submitted_at ≥ 마감+30초 | 0 | 0 | 0 |
| 8a | submitted_at ≥ 마감 | 0 | 271 | 참고 |

제출 시각 분포(마감 기준 10초 칸): -40초 49, -30초 90, -20초 90, -10초 90. 마감 뒤 제출은 없다.

### 짧은 타임아웃 뒤 내 지원서 확인 (16명)

타임아웃 직후 `GET /api/v2/recruiting/applications`로 확인한 결과와 DB가 다르다.

| | 회원 |
|---|---|
| 확인 결과 "저장됨", DB도 저장 | 5 |
| 확인 결과 "없음", DB는 저장 (거짓 음성) | 10 |
| 확인 결과 "없음", DB도 없음 (마감 뒤 출발) | 1 |

거짓 음성 10명은 모두 확인 요청이 제출 출발 51~54ms 뒤였다. 서버가 그 제출을 아직 처리 중(커밋 전)이라 목록에 없었다.
"저장됨" 5명 중 3명은 겹쳐 누른 요청이 끝난 뒤(217~351ms)에 확인했다. 자세한 값은 `before/short-timeout-checks.txt`.
47명에게 50ms 타임아웃을 걸었지만 31명은 50ms 안에 응답을 받아 확인 단계로 가지 않았다.

## 관찰 — 서버 지표

관리 포트 `/actuator/prometheus`를 1초마다 읽은 표본 168개(`run-recruiting-submit.sh`의 `metrics.log`). 1초 표본이라 순간 최고치는 놓칠 수 있다.
Grafana·컨테이너 지표는 로컬이라 없다.

| 지표 | 보는 이유 | before | after |
|---|---|---|---|
| `tomcat_threads_busy_threads` 최대 | 요청 스레드 포화 | 2 | 2 |
| `hikaricp_connections_active` 최대 | 동시 트랜잭션 | 5 / 10 | 4 / 10 |
| `hikaricp_connections_pending` 최대 | 커넥션 대기 (락 대기가 커넥션을 붙잡는지) | 0 | 0 |
| `hikaricp_connections_acquire` 평균 / 최대 | 커넥션 획득 지연 | 0.40 ms / 37 ms | 0.38 ms / 24 ms |
| 제출 p95 | 사용자 체감 | 98 ms | 110 ms |
| 409 비율 | 겹쳐 누르기·마감 거절 비중 | 58.3% | 23.2% |

- ② 앱 내부: 포화 없음. Tomcat 스레드 최대 2, Hikari pending 0. 이 부하(최고 18 req/s)는 로컬 단일 인스턴스 한계보다 훨씬 낮다.
- ③ DB 내부: 관측 안 함 (로컬). 락 대기 초과(`RECRUITING-0322`) 0으로 간접 확인.
- ④·⑤: 로컬이라 해당 없음.

## 결론 / 다음 액션

- before: 지금 코드는 중복 0, 롤백 누수 0, 남은 DRAFT 0, 5xx 0을 지킨다. 마감 전에 출발한 요청의 누락도 0이다.
  "누락 0"을 깨는 것은 유예가 없다는 점 하나다. 마감~마감+30초에 출발한 270명이 전원 `RECRUITING-0332`를 받았다.
- 짧은 타임아웃 뒤 바로 내 지원서를 확인하면 저장된 지원서가 안 보일 수 있다(16명 중 10명). 클라이언트가 이 결과만 보고
  "제출 안 됨"으로 안내하면 안 된다. 마감 전이라면 다시 제출해 `RECRUITING-0301`을 받는 것으로 이미 지원했음을 알 수 있다.
- after에서 볼 것: 1번 누락 270 → 0, `RECRUITING-0332`는 마감+30초 뒤 출발한 요청에만, 3~8번 0 유지,
  새 "제출 처리 중" 409 코드를 `RECRUITING_ALLOWED_4XX_CODES`에 더해 k6 판정 통과, p95·409 비율·Hikari pending 변화.
- 이 부하는 처리량 한계를 재지 않는다(최고 18 req/s). 한계가 궁금하면 `RATE`를 올리거나 회원 수를 늘려 따로 잰다.

---

## after — 제출 흐름 변경 뒤 (채울 곳)

- 커밋: `3e993326`. 산출물은 `after/`이고 `short-timeout-checks.txt`는 요청별 기록(`requests.jsonl`, 커밋하지 않음)에서 before와 같은 모양으로 뽑았다.
- 바뀐 점: 서버 도착 시각으로 판정, 제출만 마감 뒤 30초 유예, 이미 지원을 마감보다 먼저, 회차·회원 제출 try-lock(`0334`), 기수·회원 락 대기 10초, `client_requested_at` 저장.
- 실행 명령: before와 같고 `RECRUITING_ALLOWED_4XX_CODES=RECRUITING-0301,RECRUITING-0334`만 더했다. k6 종료 코드 0.
- 결론:
  - "누락 0"을 채웠다. before에서 거절되던 마감~+30초 출발 270명이 모두 저장됐다. 마감+30초 뒤 출발은 모두 `0332`로 거절됐고, 마감+30초 뒤 `submitted_at`은 0건이다.
  - 중복·롤백 누수·남은 DRAFT·5xx는 계속 0이다.
  - 겹쳐 누른 요청은 `0301` 또는 `0334`로 돌아갔다. 첫 요청이 `0334`를 받은 3건은 두 번째 요청이 먼저 락을 잡은 경우이고, 세 회원 모두 지원서는 1건이다.
  - 201 수와 p95가 늘어난 것은 유예 구간 270명이 실제로 저장(쓰기)까지 가서다. Hikari pending 0, Tomcat busy 최대 2로 포화는 없다.
  - 짧은 타임아웃 뒤 바로 확인하면 25명 중 17명이 "없음"이었지만 DB에는 모두 저장돼 있었다(확인이 제출 출발 50~54ms 뒤). 프론트는 몇 초 뒤 조회하거나 다시 제출해 `0301`·`0334`로 확인한다. README와 Swagger에 적었다.
  - 측정 중 같은 노트북에서 `spotlessCheck`를 한 번(수 초) 돌렸다. 지연 값에 약간 섞였을 수 있다. 한 번만 쟀으므로 같은 값이 다시 나오는지는 모른다.
