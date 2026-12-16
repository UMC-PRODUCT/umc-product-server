import { buildOptions } from "./profiles.js";

// spike 프로필의 고정 구간(config/profiles.js). 급등 10초 → 유지 → 30초 동안 0으로 감소.
export const SPIKE_RAMP_SECONDS = 10;
export const SPIKE_RECOVERY_SECONDS = 30;
// 서버 RecruitingErrorCode.RECRUITING_APPLICATION_ALREADY_EXISTS. 겹쳐 누른 요청의 정상 응답이다.
export const ALREADY_APPLIED = "RECRUITING-0301";

const number = (value, fallback) => (value === undefined || value === "" ? fallback : Number(value));

function ratio(name, value) {
  if (!Number.isFinite(value) || value < 0 || value > 1) throw new Error(`${name}는 0~1 사이 숫자여야 합니다`);
  return value;
}

function positive(name, value) {
  if (!Number.isFinite(value) || value <= 0) throw new Error(`${name}는 양수여야 합니다`);
  return value;
}

/**
 * 환경변수에서 recruiting-submit 설정을 읽는다. 기본값은 승인된 계획(마감 30초 전 급등, 마감 30초 뒤까지 유지,
 * 20% 겹쳐 누르기 2~3번·0~300ms 간격, 10% 짧은 타임아웃 뒤 내 지원서 확인)이다.
 */
export function readSubmitConfig(env) {
  const allowed = (env.RECRUITING_ALLOWED_4XX_CODES || ALREADY_APPLIED)
    .split(",").map((code) => code.trim()).filter(Boolean);
  return {
    rate: env.RATE ? positive("RATE", Number(env.RATE)) : null,
    preDeadlineSeconds: positive("RECRUITING_PRE_DEADLINE_SECONDS", number(env.RECRUITING_PRE_DEADLINE_SECONDS, 30)),
    postDeadlineSeconds: positive("RECRUITING_POST_DEADLINE_SECONDS", number(env.RECRUITING_POST_DEADLINE_SECONDS, 30)),
    duplicateRatio: ratio("RECRUITING_DUPLICATE_RATIO", number(env.RECRUITING_DUPLICATE_RATIO, 0.2)),
    duplicateMaxGapMs: positive("RECRUITING_DUPLICATE_MAX_GAP_MS", number(env.RECRUITING_DUPLICATE_MAX_GAP_MS, 300)),
    shortTimeoutRatio: ratio("RECRUITING_SHORT_TIMEOUT_RATIO", number(env.RECRUITING_SHORT_TIMEOUT_RATIO, 0.1)),
    shortTimeoutMs: positive("RECRUITING_SHORT_TIMEOUT_MS", number(env.RECRUITING_SHORT_TIMEOUT_MS, 50)),
    requestTimeoutSeconds: positive("RECRUITING_REQUEST_TIMEOUT_SECONDS",
      number(env.RECRUITING_REQUEST_TIMEOUT_SECONDS, 30)),
    tokenTtlMinutes: positive("RECRUITING_TOKEN_TTL_MINUTES", number(env.RECRUITING_TOKEN_TTL_MINUTES, 60)),
    planSeed: number(env.RECRUITING_PLAN_SEED, 1),
    allowed4xxCodes: allowed,
  };
}

/**
 * 회원 수만 주어졌을 때의 최고 도착률. 급등·유지 구간에 약 93%가, 회복 구간 초반에 나머지가 첫 요청을 보낸다.
 * 그래서 마감+유예 뒤 늦은 요청이 몇 건 생겨 "늦은 제출은 저장되지 않는다"도 함께 본다.
 */
export function defaultRate(memberCount, config) {
  const holdSeconds = config.preDeadlineSeconds + config.postDeadlineSeconds;
  return Math.max(Math.ceil(memberCount / (holdSeconds + SPIKE_RAMP_SECONDS)), 1);
}

/**
 * spike 프로필 그대로에 setup 대기 시간과 이 시나리오의 판정 기준만 바꾼다.
 * http_req_failed·p95 기준은 뺀다. 409는 정상 응답이고 p95는 아직 목표가 없어 기록만 한다.
 */
export function submitOptions(config, memberCount) {
  const rate = config.rate || defaultRate(memberCount, config);
  const base = buildOptions("spike", String(rate), `${config.preDeadlineSeconds + config.postDeadlineSeconds}s`);
  return {
    ...base,
    setupTimeout: "15m",
    thresholds: {
      recruiting_submit_5xx: ["count==0"],
      recruiting_submit_unexpected_4xx: ["count==0"],
    },
  };
}

// 회원 순번마다 같은 행동이 나오도록 고정 seed 난수를 쓴다(mulberry32).
function random(seed) {
  let state = seed >>> 0;
  return () => {
    state = (state + 0x6d2b79f5) >>> 0;
    let t = state;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

/**
 * 회원 순번 하나의 행동. clicks는 같은 제출을 보내는 횟수(1~3), gapsMs는 앞 요청 출발부터 다음 요청까지의 간격,
 * shortTimeout이면 첫 요청을 짧은 타임아웃으로 보내고 응답을 못 받으면 내 지원서 목록으로 저장 여부를 확인한다.
 */
export function planMember(index, config) {
  const next = random(config.planSeed * 1_000_003 + index);
  const duplicate = next() < config.duplicateRatio;
  const clicks = duplicate ? (next() < 0.5 ? 2 : 3) : 1;
  const gapsMs = Array.from({ length: clicks - 1 }, () => Math.floor(next() * (config.duplicateMaxGapMs + 1)));
  const shortTimeout = next() < config.shortTimeoutRatio;
  return { clicks, gapsMs, shortTimeout };
}

/**
 * 응답 하나를 판정용 분류로 바꾼다. 마감+유예 전에 출발한 요청의 4xx만 "예상 밖 4xx" 후보다.
 * 마감+유예 뒤 요청의 RECRUITING-0332는 정상 거절이다.
 */
export function classify(record, timing, config) {
  if (record.status >= 500) return "5xx";
  if (record.status === 0) return "client-error";
  if (record.status < 400) return "success";
  const late = record.sentAt >= timing.graceEndAt;
  if (late) return "late-4xx";
  return config.allowed4xxCodes.includes(record.code) ? "allowed-4xx" : "unexpected-4xx";
}

export function validateSubmitSeed(seed) {
  const required = ["noticeId", "deadline", "memberIds", "exampleSubmitBody"];
  const missing = required.filter((key) => seed?.[key] === undefined || seed?.[key] === null);
  if (missing.length) {
    throw new Error(`recruiting-submit 시드에 ${missing.join(", ")}가 없습니다. prepare-recruiting-submit-data.sh로 만드세요`);
  }
  if (!Array.isArray(seed.memberIds) || seed.memberIds.length === 0) throw new Error("시드 memberIds가 비어 있습니다");
  if (!Number.isFinite(Date.parse(seed.deadline))) throw new Error(`시드 deadline을 읽을 수 없습니다: ${seed.deadline}`);
}

/**
 * 급등이 마감 preDeadlineSeconds 전에 최고 도착률에 닿도록 k6 시나리오 시작 시각을 정한다.
 */
export function submitTiming(seed, config) {
  const deadlineAt = Date.parse(seed.deadline);
  return {
    deadlineAt,
    scenarioStartAt: deadlineAt - (config.preDeadlineSeconds + SPIKE_RAMP_SECONDS) * 1000,
    peakAt: deadlineAt - config.preDeadlineSeconds * 1000,
    graceEndAt: deadlineAt + config.postDeadlineSeconds * 1000,
    recoveryEndAt: deadlineAt + (config.postDeadlineSeconds + SPIKE_RECOVERY_SECONDS) * 1000,
  };
}
