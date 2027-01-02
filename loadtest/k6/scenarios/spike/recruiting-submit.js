import http from "k6/http";
import { sleep } from "k6";
import exec from "k6/execution";
import { Counter, Trend } from "k6/metrics";

import { BASE_URL, authorizationHeaders } from "../../lib/http.js";
import { loadTestOrigin } from "../../lib/target.js";
import {
  classify, planMember, readSubmitConfig, submitOptions, submitTiming, validateSubmitSeed,
} from "../../config/recruiting-submit.js";

// spike: 리크루팅 V2 마감 직전 몰림. 회원마다 한 번 제출하고, 일부는 겹쳐 누르거나 짧게 기다리다 끊는다.
// 판정은 k6가 아니라 실행 뒤 SQL이 한다(누락 0·중복 0). k6는 요청마다 기록을 console에 남긴다(RSREQ 줄).
// 실행: loadtest/scripts/run-recruiting-submit.sh (시드·토큰·기록 정리·SQL까지 한 번에)
export const requiresSeed = true;

const SUBMIT_PATH = "/api/v2/recruiting/applications";
const TAG = "recruiting-submit";
const RECORD_PREFIX = "RSREQ ";

const submitDuration = new Trend("recruiting_submit_duration", true);
const responses5xx = new Counter("recruiting_submit_5xx");
const unexpected4xx = new Counter("recruiting_submit_unexpected_4xx");
const created = new Counter("recruiting_submit_201");
const allowed4xx = new Counter("recruiting_submit_allowed_4xx");
const late4xx = new Counter("recruiting_submit_late_4xx");
const clientErrors = new Counter("recruiting_submit_client_error");
const savedAfterTimeout = new Counter("recruiting_submit_saved_after_timeout");
const unsavedAfterTimeout = new Counter("recruiting_submit_unsaved_after_timeout");
const idleIterations = new Counter("recruiting_submit_idle_iterations");
const COUNTERS = {
  "5xx": responses5xx,
  "unexpected-4xx": unexpected4xx,
  success: created,
  "allowed-4xx": allowed4xx,
  "late-4xx": late4xx,
  "client-error": clientErrors,
};

export function getOptions(seed) {
  const config = readSubmitConfig(__ENV);
  return submitOptions(config, seed?.memberIds?.length || 1);
}

export function validateSeed(seed) {
  validateSubmitSeed(seed);
}

/**
 * 토큰을 미리 모두 받고(TEST-007), k6 시나리오가 마감 기준 시각에 시작하도록 setup에서 기다린다.
 * 부하 구간에는 토큰 발급 요청이 섞이지 않는다.
 */
export function prepareRun(seed) {
  const config = readSubmitConfig(__ENV);
  const timing = submitTiming(seed, config);
  const origin = loadTestOrigin(BASE_URL);
  const tokens = {};
  const ids = seed.memberIds.map(String);
  for (let start = 0; start < ids.length; start += 50) {
    const chunk = ids.slice(start, start + 50);
    const results = http.batch(chunk.map((memberId) => {
      const path = `/test/token/access?memberId=${memberId}&expirationInMinutes=${config.tokenTtlMinutes}`;
      return { method: "GET", url: `${origin}${path}`,
        params: { headers: authorizationHeaders(path), tags: { scenario: "auth" } } };
    }));
    results.forEach((res, i) => {
      const token = (res.body || "").trim().replace(/^"|"$/g, "");
      if (res.status !== 200 || !token) throw new Error(`토큰 발급 실패 memberId=${chunk[i]} status=${res.status}`);
      tokens[chunk[i]] = token;
    });
  }
  const waitMs = timing.scenarioStartAt - Date.now();
  if (waitMs < 1000) {
    throw new Error(`마감까지 시간이 부족합니다. 시나리오 시작 예정 ${new Date(timing.scenarioStartAt).toISOString()}이 `
      + `이미 지났거나 1초 안입니다. deadlineSeconds를 늘려 다시 시딩하세요`);
  }
  console.log(`recruiting-submit: 토큰 ${ids.length}개 발급, ${Math.round(waitMs / 1000)}초 뒤 시작 `
    + `(마감 ${seed.deadline}, 최고 도착률 ${new Date(timing.peakAt).toISOString()})`);
  sleep(waitMs / 1000);
  return { tokens, timing, config };
}

export function getRunConditions(seed, context) {
  const config = context?.config || readSubmitConfig(__ENV);
  const plans = seed.memberIds.map((_, index) => planMember(index, config));
  return {
    config,
    timing: context?.timing ? Object.fromEntries(Object.entries(context.timing)
      .map(([key, value]) => [key, new Date(value).toISOString()])) : null,
    noticeId: seed.noticeId,
    memberCount: seed.memberIds.length,
    plannedClicks: plans.reduce((sum, plan) => sum + plan.clicks, 0),
    duplicateMembers: plans.filter((plan) => plan.clicks > 1).length,
    shortTimeoutMembers: plans.filter((plan) => plan.shortTimeout).length,
    loadModel: "spike: 회원 순번 = 시나리오 iteration 번호, 회원당 한 번. 순번이 회원 수를 넘으면 아무것도 보내지 않음",
  };
}

const delay = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function errorCode(res) {
  if (res.status < 400 || !res.body) return null;
  try {
    return JSON.parse(res.body).code || null;
  } catch (_) {
    return null;
  }
}

function record(entry) {
  console.log(RECORD_PREFIX + JSON.stringify(entry));
}

async function submitOnce({ memberId, index, click, clicks, token, body, timeoutMs, timing, config }) {
  const sentAt = Date.now();
  const res = await http.asyncRequest("POST", `${BASE_URL}${SUBMIT_PATH}`, body, {
    headers: { "Content-Type": "application/json", ...authorizationHeaders(SUBMIT_PATH, token) },
    tags: { scenario: TAG, click: String(click) },
    timeout: `${timeoutMs}ms`,
  });
  const entry = { kind: "submit", memberId, index, click, clicks, sentAt, status: res.status, code: errorCode(res),
    durationMs: Math.round(res.timings.duration), timeoutMs, errorCode: res.error_code || null };
  const outcome = classify(entry, timing, config);
  COUNTERS[outcome].add(1, { scenario: TAG });
  if (res.status !== 0) submitDuration.add(res.timings.duration, { scenario: TAG });
  record({ ...entry, outcome });
  return entry;
}

async function checkSaved({ memberId, index, token, noticeId, config }) {
  const sentAt = Date.now();
  const res = await http.asyncRequest("GET", `${BASE_URL}${SUBMIT_PATH}`, null, {
    headers: authorizationHeaders(SUBMIT_PATH, token),
    tags: { scenario: `${TAG}:check` },
    timeout: `${config.requestTimeoutSeconds}s`,
  });
  let saved = null;
  if (res.status === 200) {
    const applications = JSON.parse(res.body).result?.applications || [];
    saved = applications.some((application) => String(application.notice?.noticeId) === String(noticeId));
  }
  (saved ? savedAfterTimeout : unsavedAfterTimeout).add(1, { scenario: TAG });
  record({ kind: "check", memberId, index, sentAt, status: res.status, code: errorCode(res), saved,
    durationMs: Math.round(res.timings.duration) });
}

export default async function (seed, context) {
  const index = exec.scenario.iterationInTest;
  // 임계값이 표본 없이 평가되지 않도록 매 iteration 0을 더한다.
  responses5xx.add(0, { scenario: TAG });
  unexpected4xx.add(0, { scenario: TAG });
  if (index >= seed.memberIds.length) {
    idleIterations.add(1, { scenario: TAG });
    return;
  }
  const { tokens, timing, config } = context;
  const memberId = Number(seed.memberIds[index]);
  const token = tokens[String(seed.memberIds[index])];
  const plan = planMember(index, config);
  const body = JSON.stringify(seed.exampleSubmitBody);
  const normalTimeoutMs = config.requestTimeoutSeconds * 1000;

  const pending = [];
  for (let click = 1; click <= plan.clicks; click++) {
    if (click > 1) await delay(plan.gapsMs[click - 2]);
    const timeoutMs = click === 1 && plan.shortTimeout ? config.shortTimeoutMs : normalTimeoutMs;
    pending.push(submitOnce({ memberId, index, click, clicks: plan.clicks, token, body, timeoutMs, timing, config }));
  }
  const results = await Promise.all(pending);
  const first = results[0];
  if (plan.shortTimeout && first.status === 0) {
    await checkSaved({ memberId, index, token, noticeId: seed.noticeId, config });
  }
}
