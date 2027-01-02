#!/usr/bin/env bash
set -euo pipefail

# 리크루팅 제출 부하 테스트(k6 spike/recruiting-submit)용 공고와 회원을 만들고 시드 JSON을 저장한다.
# 시드 API(SEED-008, POST /test/seed/recruiting/submit-spike)가 도메인 규칙을 모두 맡고, 여기서는 호출과 저장만 한다.
#
# 사용법: SUT_URL=http://localhost:8080 loadtest/scripts/prepare-recruiting-submit-data.sh
#   RECRUITING_MEMBER_COUNT   : 공고 학교 지원자 수 (기본 600)
#   RECRUITING_DEADLINE_SECONDS: 시드가 끝난 뒤 서류 마감까지 남길 초 (기본 120)
#   RECRUITING_SEED_OUTPUT    : 저장 경로 (기본 loadtest/k6/data/recruiting-submit/<noticeId>.json)
# 마감 시각은 시드가 끝날 때부터 센다. k6는 마감 40초 전에 급등을 시작하므로 시드 뒤 곧바로 실행한다.
# 부를 때마다 새 학교·회원·공고를 추가하고 기존 데이터를 지우지 않는다.

REPO_ROOT="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
BASE_URL="${SUT_URL:?대상 앱 URL을 SUT_URL로 지정하세요}"
BASE_URL="${BASE_URL%/}"
MEMBER_COUNT="${RECRUITING_MEMBER_COUNT:-600}"
DEADLINE_SECONDS="${RECRUITING_DEADLINE_SECONDS:-120}"
OUTPUT_DIR="$REPO_ROOT/loadtest/k6/data/recruiting-submit"

for tool in curl jq; do
  command -v "$tool" >/dev/null 2>&1 || { echo "필요한 명령어가 없습니다: $tool" >&2; exit 1; }
done

# dev·Preview의 /test/**는 Traefik Basic 인증 뒤에 있다. 값이 있으면 붙인다.
test_api_auth=()
if [ -n "${TEST_API_BASIC_AUTH:-}" ]; then
  test_api_auth=(-H "Authorization: Basic $TEST_API_BASIC_AUTH")
fi

echo "[recruiting-submit] 시딩: members=$MEMBER_COUNT deadlineSeconds=$DEADLINE_SECONDS ($BASE_URL)" >&2
started="$(date +%s)"
response="$(curl -fsS -X POST "$BASE_URL/test/seed/recruiting/submit-spike" \
  -H 'Content-Type: application/json' \
  ${test_api_auth[@]+"${test_api_auth[@]}"} \
  --max-time 1800 \
  -d "{\"memberCount\":$MEMBER_COUNT,\"deadlineSeconds\":$DEADLINE_SECONDS}")"

seed="$(jq -e '.result | select(.noticeId != null and (.memberIds | length) > 0)' <<<"$response")" || {
  echo "시드 응답에 noticeId·memberIds가 없습니다: $response" >&2
  exit 1
}
notice_id="$(jq -r '.noticeId' <<<"$seed")"
mkdir -p "$OUTPUT_DIR"
output="${RECRUITING_SEED_OUTPUT:-$OUTPUT_DIR/$notice_id.json}"
printf '%s\n' "$seed" >"$output"
echo "[recruiting-submit] $(( $(date +%s) - started ))초 걸림. noticeId=$notice_id deadline=$(jq -r '.deadline' <<<"$seed") members=$(jq '.memberIds | length' <<<"$seed")" >&2
# 마지막 줄은 시드 파일 경로다. 실행 래퍼가 읽는다.
echo "$output"
