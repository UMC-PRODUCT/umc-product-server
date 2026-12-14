#!/usr/bin/env bash
set -euo pipefail

# 리크루팅 제출 부하 테스트 한 번: 시딩 → k6 spike/recruiting-submit → 요청 기록 정리 → 정합성 SQL.
# 결과는 loadtest/k6/out/recruiting-submit/<시각>/ 에 모인다(gitignore).
#
# 사용법 (저장소 루트):
#   SUT_URL=http://127.0.0.1:8080 \
#   MANAGEMENT_URL=http://127.0.0.1:9090 \
#   DATABASE_URL=postgresql://user:pass@127.0.0.1:5432/umc_product \
#   loadtest/scripts/run-recruiting-submit.sh
#
#   SUT_URL        : 대상 앱 (필수)
#   MANAGEMENT_URL : 관리 포트. 있으면 1초마다 tomcat·hikari 지표를 metrics.log에 남긴다
#   DATABASE_URL   : psql 접속 문자열. 있으면 recruiting-submit-consistency.sql을 돌려 consistency.txt에 남긴다
#   RECRUITING_SEED_FILE : 이미 만든 시드 JSON. 없으면 prepare-recruiting-submit-data.sh로 새로 만든다
#   RECRUITING_MEMBER_COUNT, RECRUITING_DEADLINE_SECONDS : 시딩 값 (prepare 스크립트 참조)
#   RATE와 RECRUITING_* k6 설정은 loadtest/k6/config/recruiting-submit.js 참조
#   K6_BIN         : k6 실행 파일 (기본 k6). script.js가 Chat 시나리오의 k6/x/monotonic을 함께 import하므로
#                    그 확장을 넣어 빌드한 k6 v2가 필요하다. 빌드 방법은 loadtest/k6/README.md
#
# 종료 코드는 k6 종료 코드다(임계값 실패 99). 실패해도 기록 정리와 SQL은 끝까지 한다.

REPO_ROOT="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
SCRIPTS="$REPO_ROOT/loadtest/scripts"
: "${SUT_URL:?대상 앱 URL을 SUT_URL로 지정하세요}"
GRACE_SECONDS="${RECRUITING_POST_DEADLINE_SECONDS:-30}"

K6_BIN="${K6_BIN:-k6}"
for tool in "$K6_BIN" jq node perl curl; do
  command -v "$tool" >/dev/null 2>&1 || { echo "필요한 명령어가 없습니다: $tool" >&2; exit 1; }
done

RUN_DIR="$REPO_ROOT/loadtest/k6/out/recruiting-submit/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$RUN_DIR"

seed_source="${RECRUITING_SEED_FILE:-}"
if [ -z "$seed_source" ]; then
  seed_source="$("$SCRIPTS/prepare-recruiting-submit-data.sh" | tail -n 1)"
fi
cp "$seed_source" "$RUN_DIR/seed.json"
notice_id="$(jq -r '.noticeId' "$RUN_DIR/seed.json")"
echo "[run] 실행 폴더 $RUN_DIR (noticeId=$notice_id, deadline=$(jq -r '.deadline' "$RUN_DIR/seed.json"))"

now_ms() { perl -MTime::HiRes=time -e 'printf "%d", time * 1000'; }

sampler_pid=""
stop_sampler() {
  if [ -n "$sampler_pid" ] && kill -0 "$sampler_pid" 2>/dev/null; then
    kill "$sampler_pid" 2>/dev/null || true
    wait "$sampler_pid" 2>/dev/null || true
  fi
}
trap stop_sampler EXIT

if [ -n "${MANAGEMENT_URL:-}" ]; then
  (
    while true; do
      at="$(now_ms)"
      curl -fsS --max-time 2 "${MANAGEMENT_URL%/}/actuator/prometheus" 2>/dev/null \
        | grep -E '^(tomcat_threads_busy_threads|hikaricp_connections_(pending|active|acquire_seconds_(count|sum|max)))[{ ]' \
        | sed "s/^/$at /" >>"$RUN_DIR/metrics.log" || true
      sleep 1
    done
  ) &
  sampler_pid=$!
fi

set +e
(
  cd "$REPO_ROOT/loadtest/k6"
  BASE_URL="$SUT_URL" PROFILE=spike SCENARIO=recruiting-submit \
    SEED_FILE="$RUN_DIR/seed.json" CHAT_RUN_DIR="$RUN_DIR" \
    "$K6_BIN" run --log-format=json --console-output="$RUN_DIR/console.log" script.js
) 2>&1 | tee "$RUN_DIR/k6.log"
k6_status="${PIPESTATUS[0]}"
set -e
stop_sampler

# setup 반환값(회원 토큰)이 summary.json에 들어가므로 지운다.
if [ -f "$RUN_DIR/summary.json" ]; then
  jq 'del(.setup_data.context.tokens)' "$RUN_DIR/summary.json" >"$RUN_DIR/summary.tmp" && mv "$RUN_DIR/summary.tmp" "$RUN_DIR/summary.json"
fi

node "$SCRIPTS/recruiting-submit-report.mjs" "$RUN_DIR" "$RUN_DIR/seed.json" "$GRACE_SECONDS"

if [ -n "${DATABASE_URL:-}" ]; then
  command -v psql >/dev/null 2>&1 || { echo "psql이 없어 정합성 SQL을 건너뜁니다" >&2; exit "$k6_status"; }
  psql "$DATABASE_URL" -X -q -v round_id="$notice_id" -v grace_seconds="$GRACE_SECONDS" \
    -f "$RUN_DIR/first-requests.sql" -f "$SCRIPTS/recruiting-submit-consistency.sql" \
    | tee "$RUN_DIR/consistency.txt"
else
  echo "[run] DATABASE_URL이 없어 정합성 SQL을 건너뜁니다. 나중에 돌리려면:" >&2
  echo "  psql \"\$DATABASE_URL\" -v round_id=$notice_id -v grace_seconds=$GRACE_SECONDS -f $RUN_DIR/first-requests.sql -f $SCRIPTS/recruiting-submit-consistency.sql" >&2
fi

echo "[run] k6 종료 코드 $k6_status. 결과: $RUN_DIR"
exit "$k6_status"
