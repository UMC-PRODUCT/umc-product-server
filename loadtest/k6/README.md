# loadtest/k6

부하 테스트 실행 코드. 문서가 아니라 러너가 실제로 쓰는 k6 스크립트다.
- HTTP 실행 명령과 설계 결정은 [상위 README](../README.md) 참조.
- Chat WebSocket/STOMP 테스트 방법과 새 시나리오 추가 방법은 [CHAT.md](CHAT.md) 참조.

## 구조

- `script.js` — 단일 entrypoint. `PROFILE`(부하 유형) × `SCENARIO`(업무 시나리오)를 REGISTRY 에서 고른다.
  `systemTags` 에서 url·name 을 제거한다 (시리즈 카디널리티 — 설계 결정 "관측" 참조).
- `config/profiles.js` — smoke(VU)/load·stress·soak(arrival-rate)/breakpoint(점증) 별 options·thresholds.
- `config/chat*.js` — Chat 전용 연결 설정, Smoke 및 반복 부하 옵션. HTTP의 `RATE`를 사용하지 않는다.
- `lib/` — `http`(공통 요청/체크·batch), `auth`(토큰 발급+VU 캐시, scenario=auth 태그), `data`(seed.json 로드), `metrics`(시나리오 에러율).
- `lib/stomp/`, `lib/chat/` — STOMP 통신과 Chat 연결·송수신·측정 공통 코드.
- `scenarios/<profile>/*.js` — 업무 시나리오. `requiresSeed` 와 default 함수를 export 한다.
- `data/seed.json` — `prepare-data.sh` 산출물(gitignore). 형태는 `seed.example.json`.
- `data/chat/` — Chat 전용 시드(gitignore). 형태는 `data/chat-seed.example.json`.
- `out/chat/` — Chat 실행 래퍼가 실행마다 생성하는 조건·결과 폴더(gitignore).

## 시나리오 추가

`scenarios/<profile>/<name>.js` 에 `requiresSeed` 와 default 함수를 만들고 `script.js` REGISTRY 에 한 줄 등록.
인증은 `lib/auth.js`, 요청은 `lib/http.js`(scenario 태그 필수 — 안 붙이면 지표가 executor 이름으로 뭉개진다).
새 시드 데이터가 필요하면 `loadtest/README.md` "확장" 절의 규모별 분기를 따른다.
- Chat은 전용 옵션과 조건 기록 함수도 등록한다. [Chat 시나리오 추가](CHAT.md#새-시나리오-추가하기) 참조.

## k6 실행 파일

`script.js`는 Chat 시나리오가 쓰는 `k6/x/monotonic`(`extensions/monotonic`, k6 v2 대상)을 함께 import한다.
그래서 확장 없는 k6로는 어떤 시나리오도 시작하지 못한다(`unknown dependency : k6/x/monotonic`).
Go가 없으면 Docker로 빌드한다. 저장소 루트에서:

```bash
docker run --rm -v "$PWD/loadtest/k6/extensions/monotonic:/ext:ro" -v "$PWD/loadtest/k6/out:/out" golang:1.26-alpine sh -c \
  'apk add -q git && go install go.k6.io/xk6/cmd/xk6@latest && cp -r /ext /tmp/ext && cd /tmp && \
   GOOS=darwin GOARCH=arm64 CGO_ENABLED=0 xk6 build v2.3.0 \
   --with github.com/UMC-PRODUCT/umc-product-server/loadtest/k6/extensions/monotonic=/tmp/ext --output /out/k6'
```

## 리크루팅 제출 (spike/recruiting-submit)

V2 지원서 제출(`POST /api/v2/recruiting/applications`)의 마감 직전 몰림을 재현하고, 뒤에 SQL로 누락·중복을 판정한다.
한 번에 돌리는 래퍼가 시딩(SEED-008) → 토큰 미리 발급 → k6 → 요청 기록 정리 → 정합성 SQL까지 한다.

```bash
K6_BIN=loadtest/k6/out/k6 \
SUT_URL=http://127.0.0.1:8080 MANAGEMENT_URL=http://127.0.0.1:9090 \
DATABASE_URL=postgresql://user:pass@127.0.0.1:5432/umc_product \
RECRUITING_MEMBER_COUNT=600 RECRUITING_DEADLINE_SECONDS=120 \
loadtest/scripts/run-recruiting-submit.sh
```

- 앱은 `app.seed.enabled=true`(`APP_SEED_ENABLED=true`)여야 한다. local 프로필 기본값은 꺼져 있다.
- 마감은 시드가 끝난 뒤 `RECRUITING_DEADLINE_SECONDS`초. k6는 마감 40초 전에 시작해 10초 급등, 마감 30초 전부터 마감 30초 뒤까지 유지, 30초 회복한다.
- 회원 순번 = iteration 번호라 회원마다 첫 요청은 한 번이다. 20%는 같은 제출을 2~3번(0~300ms 간격) 겹쳐 보내고,
  10%는 첫 요청을 50ms 타임아웃으로 끊은 뒤 내 지원서 목록으로 저장 여부를 확인한다. 설정은 `config/recruiting-submit.js`.
- 판정: 5xx 0건, 마감+30초 전에 출발한 요청의 4xx는 `RECRUITING_ALLOWED_4XX_CODES`(기본 `RECRUITING-0301`)만 허용. p95는 기록만 한다.
- 결과는 `out/recruiting-submit/<시각>/`: `requests.jsonl`(요청마다 회원·출발 시각·상태·오류 코드), `report.md`, `metrics.log`(tomcat·hikari 1초 표본), `consistency.txt`(`scripts/recruiting-submit-consistency.sql`).
- 기록 예: `docs/loadtest/runs/2026-12-14-recruiting-submit/`
