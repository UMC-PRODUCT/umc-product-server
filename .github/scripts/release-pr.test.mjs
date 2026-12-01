import assert from "node:assert/strict";
import test from "node:test";
import { AUTO_END, AUTO_START, lastReleaseSunday, nextReleaseDate, renderReleaseBody } from "./release-pr.mjs";

test("직전 릴리스 날짜에 주기를 더하고 지난 회차는 건너뛴다", () => {
    const sundayNight = new Date("2026-11-08T12:00:00Z");
    assert.equal(nextReleaseDate({ lastReleaseDate: "2026-11-08", intervalDays: 7, now: sundayNight }), "2026-11-15");
    assert.equal(nextReleaseDate({ lastReleaseDate: "2026-11-29", intervalDays: 14, now: new Date("2026-11-30T01:00:00Z") }), "2026-12-13");
    assert.equal(nextReleaseDate({ lastReleaseDate: "2026-11-01", intervalDays: 7, now: new Date("2026-11-10T01:00:00Z") }), "2026-11-15");
});

test("날짜로 된 직전 릴리스가 없으면 오늘 이후의 일요일로 정한다", () => {
    assert.equal(nextReleaseDate({ lastReleaseDate: null, intervalDays: 14, now: new Date("2026-10-31T10:00:00Z") }), "2026-11-01");
    assert.equal(nextReleaseDate({ lastReleaseDate: null, intervalDays: 14, now: new Date("2026-11-01T12:00:00Z") }), "2026-11-08");
});

test("직전 릴리스는 제목이 아니라 실제로 머지된 날이 속한 일요일로 정한다", () => {
    // 제목은 [Release] 2026-12-20 이었지만 실제로는 2026-11-29 일요일 밤(KST)에 머지됐다.
    const mergedAt = ["2026-11-18T15:20:24Z", "2026-11-29T14:48:53Z", "2026-11-10T14:13:50Z", ""];
    assert.equal(lastReleaseSunday(mergedAt), "2026-11-29");
    // 월요일 0시 넘어 머지돼도 전날 일요일 릴리스로 본다.
    assert.equal(lastReleaseSunday(["2026-11-01T17:21:49Z"]), "2026-11-01");
    assert.equal(lastReleaseSunday(["2026-11-18T15:20:24Z"]), "2026-11-15");
    assert.equal(lastReleaseSunday([""]), null);
});

test("틀린 제목이 쌓여도 다음 릴리스 날짜가 밀리지 않는다", () => {
    const lastReleaseDate = lastReleaseSunday(["2026-11-29T14:48:53Z"]);
    const now = new Date("2026-11-30T06:12:49Z");
    assert.equal(nextReleaseDate({ lastReleaseDate, intervalDays: 7, now }), "2026-12-06");
    assert.equal(nextReleaseDate({ lastReleaseDate, intervalDays: 14, now }), "2026-12-13");
});

test("본문이 없으면 자동 영역과 직접 쓰는 영역을 함께 만든다", () => {
    const body = renderReleaseBody("", ["[Feat] 차단 기능 (#1439)", "", "[Fix] 권한 조회 오류 (#1455)"]);
    assert.ok(body.startsWith(`${AUTO_START}\n## 포함된 PR`));
    assert.match(body, /- \[Feat\] 차단 기능 \(#1439\)\n- \[Fix\] 권한 조회 오류 \(#1455\)\n<!-- release-auto:end -->/);
    assert.match(body, /## 바뀌는 계약/);
});

test("자동 영역만 바꾸고 사람이 쓴 내용은 그대로 둔다", () => {
    const existing = `${AUTO_START}\n## 포함된 PR\n\n- 예전 항목\n${AUTO_END}\n\n## 바뀌는 계약\n\n- GET /api/v1/gisu/active 삭제 (담당자 확인 완료)\n`;
    const body = renderReleaseBody(existing, ["[Feat] 새 항목 (#1500)"]);
    assert.doesNotMatch(body, /예전 항목/);
    assert.match(body, /- \[Feat\] 새 항목 \(#1500\)/);
    assert.match(body, /- GET \/api\/v1\/gisu\/active 삭제 \(담당자 확인 완료\)\n$/);
});
