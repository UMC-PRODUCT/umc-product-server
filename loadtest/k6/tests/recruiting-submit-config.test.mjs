import assert from "node:assert/strict";
import test from "node:test";

import {
  classify, defaultRate, planMember, readSubmitConfig, submitOptions, submitTiming, validateSubmitSeed,
} from "../config/recruiting-submit.js";

const config = readSubmitConfig({});

test("기본 설정은 승인된 계획(마감 전후 30초, 겹쳐 누르기 20%, 짧은 타임아웃 10%, 0301만 허용)을 따른다", () => {
  assert.equal(config.preDeadlineSeconds, 30);
  assert.equal(config.postDeadlineSeconds, 30);
  assert.equal(config.duplicateRatio, 0.2);
  assert.equal(config.duplicateMaxGapMs, 300);
  assert.equal(config.shortTimeoutRatio, 0.1);
  assert.deepEqual(config.allowed4xxCodes, ["RECRUITING-0301"]);
});

test("허용할 4xx 코드는 쉼표로 늘릴 수 있다", () => {
  const custom = readSubmitConfig({ RECRUITING_ALLOWED_4XX_CODES: "RECRUITING-0301, RECRUITING-0399" });
  assert.deepEqual(custom.allowed4xxCodes, ["RECRUITING-0301", "RECRUITING-0399"]);
});

test("비율이 0~1 밖이면 부하를 주기 전에 거부한다", () => {
  assert.throws(() => readSubmitConfig({ RECRUITING_DUPLICATE_RATIO: "1.5" }), /RECRUITING_DUPLICATE_RATIO/);
});

test("회원 행동은 순번마다 고정되고, 많이 뽑으면 겹쳐 누르기·짧은 타임아웃 비율이 설정에 가깝다", () => {
  assert.deepEqual(planMember(7, config), planMember(7, config));
  const plans = Array.from({ length: 5000 }, (_, index) => planMember(index, config));
  const duplicate = plans.filter((plan) => plan.clicks > 1).length / plans.length;
  const shortTimeout = plans.filter((plan) => plan.shortTimeout).length / plans.length;
  assert.ok(Math.abs(duplicate - 0.2) < 0.02, `겹쳐 누르기 ${duplicate}`);
  assert.ok(Math.abs(shortTimeout - 0.1) < 0.02, `짧은 타임아웃 ${shortTimeout}`);
  for (const plan of plans) {
    assert.ok(plan.clicks >= 1 && plan.clicks <= 3);
    assert.equal(plan.gapsMs.length, plan.clicks - 1);
    assert.ok(plan.gapsMs.every((gap) => gap >= 0 && gap <= 300));
  }
});

test("급등이 마감 30초 전에 최고 도착률에 닿도록 시나리오를 마감 40초 전에 시작한다", () => {
  const timing = submitTiming({ deadline: "2026-12-14T12:00:00Z" }, config);
  assert.equal(new Date(timing.scenarioStartAt).toISOString(), "2026-12-14T11:59:20.000Z");
  assert.equal(new Date(timing.peakAt).toISOString(), "2026-12-14T11:59:30.000Z");
  assert.equal(new Date(timing.graceEndAt).toISOString(), "2026-12-14T12:00:30.000Z");
});

test("spike 프로필 모양을 쓰고 판정은 5xx 0건과 예상 밖 4xx 0건뿐이다", () => {
  const options = submitOptions(config, 700);
  const stages = options.scenarios.spike.stages;
  assert.deepEqual(stages.map((stage) => stage.duration), ["10s", "60s", "30s"]);
  assert.equal(stages[0].target, defaultRate(700, config));
  assert.deepEqual(Object.keys(options.thresholds).sort(),
    ["recruiting_submit_5xx", "recruiting_submit_unexpected_4xx"]);
});

test("마감+유예 전에 출발한 요청의 4xx만 허용 목록으로 판정하고, 그 뒤 요청의 거절은 따로 센다", () => {
  const timing = { graceEndAt: 1000 };
  assert.equal(classify({ status: 201, sentAt: 10 }, timing, config), "success");
  assert.equal(classify({ status: 409, code: "RECRUITING-0301", sentAt: 10 }, timing, config), "allowed-4xx");
  assert.equal(classify({ status: 409, code: "RECRUITING-0332", sentAt: 10 }, timing, config), "unexpected-4xx");
  assert.equal(classify({ status: 409, code: "RECRUITING-0332", sentAt: 1000 }, timing, config), "late-4xx");
  assert.equal(classify({ status: 500, sentAt: 10 }, timing, config), "5xx");
  assert.equal(classify({ status: 0, sentAt: 10 }, timing, config), "client-error");
});

test("시드에 필요한 값이 빠지면 무엇을 해야 하는지 알려 준다", () => {
  assert.throws(() => validateSubmitSeed({ memberIds: [1] }), /prepare-recruiting-submit-data.sh/);
});
