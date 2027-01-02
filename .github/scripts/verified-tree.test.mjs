import assert from "node:assert/strict";
import test from "node:test";
import { artifactName, findVerifiedRunId, lookUp } from "./verified-tree.mjs";

const tree = "a".repeat(40);
const name = `verified-tree-${tree}`;
const artifact = (overrides = {}) => ({
    name,
    expired: false,
    workflow_run: { id: 7, repository_id: 1, head_repository_id: 1 },
    ...overrides,
});

test("이 저장소에서 남긴 표식이 있으면 그 실행을 찾는다", () => {
    assert.equal(findVerifiedRunId([artifact()], name), 7);
});

test("표식이 없거나 다른 tree의 표식이면 검증되지 않은 코드로 본다", () => {
    assert.equal(findVerifiedRunId([], name), null);
    assert.equal(findVerifiedRunId([artifact({ name: `verified-tree-${"b".repeat(40)}` })], name), null);
});

test("만료된 표식은 믿지 않는다", () => {
    assert.equal(findVerifiedRunId([artifact({ expired: true })], name), null);
});

test("fork에서 만들었거나 출처를 알 수 없는 표식은 믿지 않는다", () => {
    const fork = artifact({ workflow_run: { id: 8, repository_id: 1, head_repository_id: 2 } });
    assert.equal(findVerifiedRunId([fork], name), null);
    assert.equal(findVerifiedRunId([artifact({ workflow_run: null })], name), null);
    assert.equal(findVerifiedRunId([artifact({ workflow_run: { id: 9 } })], name), null);
    assert.equal(findVerifiedRunId([fork, artifact()], name), 7);
});

test("조회가 실패하면 검증되지 않은 코드로 보고 오류를 함께 돌려준다", () => {
    const failure = new Error("rate limited");
    const result = lookUp(tree, () => {
        throw failure;
    });
    assert.deepEqual(result, { name, runId: null, error: failure });
});

test("tree SHA가 아니면 거부한다", () => {
    for (const value of ["", "abc", "A".repeat(40), `${tree}\n`]) {
        assert.throws(() => artifactName(value));
    }
});
