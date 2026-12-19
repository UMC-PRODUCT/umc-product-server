#!/usr/bin/env node
// recruiting-submit 실행 폴더의 k6 기록을 정리한다. run-recruiting-submit.sh가 k6 뒤에 부른다.
//   입력: <실행 폴더>/console.log(k6 --console-output, JSON 줄), metrics.log(선택, 관리 포트 prometheus 표본)
//   출력: requests.jsonl(요청당 1줄), first-requests.sql(SQL 누락 판정용 임시 테이블), report.json, report.md
// 사용법: node loadtest/scripts/recruiting-submit-report.mjs <실행 폴더> <시드 JSON> [유예 초=30]
import { readFileSync, writeFileSync, existsSync } from "node:fs";
import { join } from "node:path";

const [runDir, seedFile, graceArg] = process.argv.slice(2);
if (!runDir || !seedFile) {
  console.error("사용법: recruiting-submit-report.mjs <실행 폴더> <시드 JSON> [유예 초]");
  process.exit(1);
}
const graceSeconds = Number(graceArg || 30);
const seed = JSON.parse(readFileSync(seedFile, "utf8"));
const deadlineAt = Date.parse(seed.deadline);
const graceEndAt = deadlineAt + graceSeconds * 1000;

const records = readFileSync(join(runDir, "console.log"), "utf8").split("\n")
  .filter(Boolean)
  .map((line) => { try { return JSON.parse(line).msg; } catch (_) { return null; } })
  .filter((msg) => typeof msg === "string" && msg.startsWith("RSREQ "))
  .map((msg) => JSON.parse(msg.slice(6)));
writeFileSync(join(runDir, "requests.jsonl"), records.map((r) => JSON.stringify(r)).join("\n") + "\n");

const submits = records.filter((r) => r.kind === "submit");
const checks = records.filter((r) => r.kind === "check");
const label = (r) => (r.status === 0 ? `0 (client ${r.errorCode})` : r.code ? `${r.status} ${r.code}` : String(r.status));
const window = (r) => (r.sentAt < deadlineAt ? "before-deadline" : r.sentAt < graceEndAt ? "grace" : "late");

function countBy(items, key) {
  const counts = {};
  for (const item of items) counts[key(item)] = (counts[key(item)] || 0) + 1;
  return Object.fromEntries(Object.entries(counts).sort());
}

function percentile(values, p) {
  if (values.length === 0) return null;
  const sorted = [...values].sort((a, b) => a - b);
  return sorted[Math.min(sorted.length - 1, Math.ceil((p / 100) * sorted.length) - 1)];
}

function latency(items) {
  const durations = items.filter((r) => r.status !== 0).map((r) => r.durationMs);
  return { n: durations.length, p50: percentile(durations, 50), p95: percentile(durations, 95),
    p99: percentile(durations, 99), max: durations.length ? Math.max(...durations) : null };
}

// 회원별 첫 요청(click 1)의 출발 시각과 201을 받은 적이 있는지.
const firstByMember = new Map();
for (const r of submits) {
  const current = firstByMember.get(r.memberId) || { firstSentAt: Infinity, got201: false };
  current.firstSentAt = Math.min(current.firstSentAt, r.sentAt);
  current.got201 = current.got201 || r.status === 201;
  firstByMember.set(r.memberId, current);
}
const firsts = [...firstByMember.entries()];
const values = firsts.map(([memberId, v]) =>
  `(${memberId}, to_timestamp(${v.firstSentAt / 1000}), ${v.got201})`);
writeFileSync(join(runDir, "first-requests.sql"), [
  "CREATE TEMP TABLE k6_first_request (member_id BIGINT PRIMARY KEY, first_sent_at TIMESTAMPTZ NOT NULL, got_201 BOOLEAN NOT NULL);",
  values.length ? `INSERT INTO k6_first_request VALUES\n${values.join(",\n")};` : "",
].join("\n") + "\n");

// 초당 출발 요청 수(제출만). RPS 최고치와 평균을 본다.
const perSecond = countBy(submits, (r) => Math.floor(r.sentAt / 1000));
const seconds = Object.keys(perSecond).map(Number);
const span = seconds.length ? Math.max(...seconds) - Math.min(...seconds) + 1 : 0;

function prometheusSummary() {
  const file = join(runDir, "metrics.log");
  if (!existsSync(file)) return null;
  const series = {};
  for (const line of readFileSync(file, "utf8").split("\n")) {
    const match = line.match(/^(\d+) (\w+)(\{[^}]*\})? ([0-9.eE+-]+|NaN)$/);
    if (!match) continue;
    const [, at, name, labels = "", value] = match;
    const key = name.startsWith("http_server_requests") ? `${name}${labels.includes('method="POST"') ? "{POST}" : "{GET}"}` : name;
    (series[key] ||= []).push({ at: Number(at), value: Number(value) });
  }
  const max = (key) => (series[key] ? Math.max(...series[key].map((s) => s.value)) : null);
  const delta = (key) => (series[key] ? series[key].at(-1).value - series[key][0].value : null);
  const acquireCount = delta("hikaricp_connections_acquire_seconds_count");
  const acquireSum = delta("hikaricp_connections_acquire_seconds_sum");
  return {
    samples: series.tomcat_threads_busy_threads?.length || 0,
    tomcatBusyThreadsMax: max("tomcat_threads_busy_threads"),
    hikariActiveMax: max("hikaricp_connections_active"),
    hikariPendingMax: max("hikaricp_connections_pending"),
    hikariAcquireMaxSeconds: max("hikaricp_connections_acquire_seconds_max"),
    hikariAcquireMeanMs: acquireCount ? (acquireSum / acquireCount) * 1000 : null,
    hikariAcquireCount: acquireCount,
  };
}

const allowed = (process.env.RECRUITING_ALLOWED_4XX_CODES || "RECRUITING-0301").split(",").map((c) => c.trim());
const conflict409 = submits.filter((r) => r.status === 409).length;
const report = {
  noticeId: seed.noticeId,
  deadline: seed.deadline,
  graceEnd: new Date(graceEndAt).toISOString(),
  members: seed.memberIds.length,
  membersWhoSent: firstByMember.size,
  membersFirstBeforeGraceEnd: firsts.filter(([, v]) => v.firstSentAt < graceEndAt).length,
  membersFirstBeforeDeadline: firsts.filter(([, v]) => v.firstSentAt < deadlineAt).length,
  submits: submits.length,
  byStatus: countBy(submits, label),
  byClick: countBy(submits, (r) => `click${r.click} ${label(r)}`),
  byWindow: countBy(submits, (r) => `${window(r)} ${label(r)}`),
  byOutcome: countBy(submits, (r) => r.outcome),
  thresholds: {
    "5xx": submits.filter((r) => r.status >= 500).length,
    unexpected4xxBeforeGraceEnd: submits.filter((r) => r.status >= 400 && r.status < 500
      && r.sentAt < graceEndAt && !allowed.includes(r.code)).length,
  },
  ratio409: submits.length ? conflict409 / submits.length : null,
  latencyMs: { all: latency(submits), click1: latency(submits.filter((r) => r.click === 1)),
    status201: latency(submits.filter((r) => r.status === 201)), status409: latency(submits.filter((r) => r.status === 409)) },
  rps: { peakDeparture: seconds.length ? Math.max(...Object.values(perSecond)) : 0,
    meanDeparture: span ? submits.length / span : 0, spanSeconds: span },
  shortTimeoutChecks: { total: checks.length, saved: checks.filter((c) => c.saved === true).length,
    notSaved: checks.filter((c) => c.saved === false).length,
    failed: checks.filter((c) => c.saved === null).length },
  server: prometheusSummary(),
};
writeFileSync(join(runDir, "report.json"), JSON.stringify(report, null, 2) + "\n");

const table = (title, counts) => [`### ${title}`, "", "| 구분 | 건수 |", "|---|---|",
  ...Object.entries(counts).map(([k, v]) => `| ${k} | ${v} |`), ""].join("\n");
const fmt = (v, digits = 0) => (v === null || v === undefined ? "-" : Number(v).toFixed(digits));
const lat = (l) => `n=${l.n} p50=${fmt(l.p50)} p95=${fmt(l.p95)} p99=${fmt(l.p99)} max=${fmt(l.max)}`;
const s = report.server;
writeFileSync(join(runDir, "report.md"), [
  `## recruiting-submit 결과 (noticeId ${report.noticeId}, 마감 ${report.deadline})`, "",
  `- 회원 ${report.members}명 중 요청을 보낸 회원 ${report.membersWhoSent}명`
    + ` (마감 전 첫 요청 ${report.membersFirstBeforeDeadline}, 마감+${graceSeconds}s 전 첫 요청 ${report.membersFirstBeforeGraceEnd})`,
  `- 제출 요청 ${report.submits}건, 409 비율 ${fmt(report.ratio409 * 100, 1)}%`,
  `- k6 판정: 5xx ${report.thresholds["5xx"]}건, 마감+유예 전 예상 밖 4xx ${report.thresholds.unexpected4xxBeforeGraceEnd}건`
    + ` (허용 ${allowed.join(",")})`,
  `- 지연(ms) 전체 ${lat(report.latencyMs.all)}`,
  `- 지연(ms) 201 ${lat(report.latencyMs.status201)} / 409 ${lat(report.latencyMs.status409)}`,
  `- 출발 RPS 최고 ${report.rps.peakDeparture}, 평균 ${fmt(report.rps.meanDeparture, 1)} (${report.rps.spanSeconds}초)`,
  `- 짧은 타임아웃 뒤 확인 ${report.shortTimeoutChecks.total}건: 저장됨 ${report.shortTimeoutChecks.saved},`
    + ` 안 됨 ${report.shortTimeoutChecks.notSaved}, 확인 실패 ${report.shortTimeoutChecks.failed}`,
  s ? `- 서버(표본 ${s.samples}개): tomcat busy 최대 ${fmt(s.tomcatBusyThreadsMax)}, hikari active 최대 ${fmt(s.hikariActiveMax)},`
    + ` pending 최대 ${fmt(s.hikariPendingMax)}, acquire 최대 ${fmt(s.hikariAcquireMaxSeconds * 1000, 1)}ms·평균 ${fmt(s.hikariAcquireMeanMs, 2)}ms`
    : "- 서버 지표: 표본 없음 (MANAGEMENT_URL 미지정)",
  "",
  table("상태별", report.byStatus),
  table("마감 기준 구간별 (before-deadline / grace = 마감~마감+유예 / late)", report.byWindow),
  table("클릭 순서별 (click1 = 첫 요청, click2·3 = 겹쳐 누른 요청)", report.byClick),
].join("\n"));
console.log(readFileSync(join(runDir, "report.md"), "utf8"));
