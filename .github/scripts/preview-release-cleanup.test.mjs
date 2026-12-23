import assert from "node:assert/strict";
import { execFile } from "node:child_process";
import { cpSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { createServer } from "node:http";
import { tmpdir } from "node:os";
import { join } from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";
import { promisify } from "node:util";

const exec = promisify(execFile);
const REPOSITORY = "UMC-PRODUCT/umc-product-server";
const RELEASES = "argocd/preview-releases";
const workflow = readFileSync(new URL("../workflows/preview-release-cleanup.yml", import.meta.url), "utf8");

const block = (text, indent, key) =>
    new RegExp(`^ {${indent}}${key}:.*\\n((?: {${indent + 1}}.*\\n|\\n)*)`, "m").exec(text)?.[1];
const triggers = [...block(workflow, 0, "on").matchAll(/^ {2}(\w+):/gm)].map(([, name]) => name);
const job = block(workflow, 2, "remove-release");
const steps = job.split(/^ {6}- /m).slice(1).filter((step) => /^ {8}run: \|/m.test(step));

const contains = (list, item) => list.includes(item);
const evaluate = (expression, github) =>
    new Function("github", "contains", `return ${expression};`)(github, contains);

function isTarget(github) {
    return evaluate(`Boolean(${block(job, 4, "if").replaceAll(".labels.*.name", ".labels.map(label => label.name)")})`, github);
}

// 없는 속성을 읽으면 GitHub 표현식은 오류 대신 빈 문자열을 준다.
function stepEnvironment(step, github) {
    const entries = [...(block(step, 8, "env") ?? "").matchAll(/^ {10}(\w+): \$\{\{ (.+) \}\}$/gm)];
    return Object.fromEntries(entries.map(([, name, expression]) =>
        [name, String(evaluate(expression.replaceAll(".", "?."), github) ?? "")]));
}

function release(prNumber) {
    const headSha = "a".repeat(40);
    return JSON.stringify({
        release: { prNumber, headSha, imageTag: headSha.slice(0, 12), imageDigest: `sha256:${"b".repeat(64)}` },
    });
}

const pullRequest = (change = {}) => ({
    state: "open", base: { ref: "develop" }, labels: [{ name: "preview" }],
    head: { repo: { full_name: REPOSITORY } }, ...change,
});

// 값은 PR 조회 API의 응답이고, null이면 조회가 실패한다.
async function previewWorld(t, pullRequests) {
    const root = mkdtempSync(join(tmpdir(), "umc-preview-cleanup-test-"));
    const git = async (directory, ...args) =>
        (await exec("git", ["-C", directory, "-c", "user.name=Test", "-c", "user.email=test@example.invalid", ...args])).stdout;
    const infra = join(root, "infra");
    await git(root, "init", "--quiet", "--bare", "--initial-branch=main", "remote.git");
    await git(root, "clone", "--quiet", "remote.git", "infra");
    mkdirSync(join(infra, RELEASES), { recursive: true });
    writeFileSync(join(infra, RELEASES, ".gitkeep"), "");
    for (const prNumber of Object.keys(pullRequests)) {
        writeFileSync(join(infra, RELEASES, `pr-${prNumber}.json`), release(prNumber));
    }
    await git(infra, "add", "-A");
    await git(infra, "commit", "--quiet", "-m", "initial");
    await git(infra, "push", "--quiet", "origin", "HEAD:main");
    cpSync(fileURLToPath(new URL(".", import.meta.url)), join(root, "backend/.github/scripts"), { recursive: true });

    const api = createServer((request, response) => {
        const prNumber = new RegExp(`^/repos/${REPOSITORY}/pulls/(\\d+)$`).exec(request.url)?.[1];
        const pr = request.headers.authorization === "Bearer token" && pullRequests[prNumber];
        response.writeHead(pr ? 200 : 500, { "content-type": "application/json" });
        response.end(JSON.stringify(pr ?? {}));
    });
    await new Promise((resolve) => api.listen(0, "127.0.0.1", resolve));
    t.after(() => {
        api.close();
        rmSync(root, { recursive: true, force: true });
    });

    return {
        async runWorkflow(eventName, event = {}) {
            assert.ok(triggers.includes(eventName), `${eventName} 이벤트가 정리 workflow를 시작하지 않는다`);
            const github = { repository: REPOSITORY, token: "token", event_name: eventName, event };
            assert.ok(isTarget(github), `${eventName} 이벤트에서 정리 job이 건너뛰어진다`);
            for (const step of steps) {
                assert.doesNotMatch(step, /^ {8}if:/m, "이 테스트는 step의 if를 평가하지 않는다");
                await exec("bash", ["-e", "-c", block(step, 8, "run").replace(/^ {10}/gm, "")], {
                    cwd: join(root, /^ {8}working-directory: (.+)$/m.exec(step)?.[1] ?? "."),
                    env: {
                        ...process.env,
                        GITHUB_API_URL: `http://127.0.0.1:${api.address().port}`,
                        ...stepEnvironment(step, github),
                    },
                });
            }
        },
        async recordedPrNumbers() {
            const files = await git(join(root, "remote.git"), "ls-tree", "--name-only", "main", `${RELEASES}/`);
            return [...files.matchAll(/pr-(\d+)\.json/g)].map(([, prNumber]) => prNumber);
        },
    };
}

for (const [title, change] of [
    ["develop과 충돌한 채 라벨을 뗀 PR", { labels: [{ name: "bug" }] }],
    ["base를 develop에서 다른 브랜치로 바꾼 PR", { base: { ref: "main" } }],
    ["develop과 충돌한 채 닫은 PR", { state: "closed" }],
]) {
    for (const eventName of ["schedule", "push"]) {
        test(`${title}의 기록은 ${eventName} 정리가 지우고, 사용 중인 preview의 기록은 남긴다`, async (t) => {
            const world = await previewWorld(t, { 7: pullRequest(), 42: pullRequest(change), 43: pullRequest(change) });
            await world.runWorkflow(eventName);
            assert.deepEqual(await world.recordedPrNumbers(), ["7"]);
        });
    }
}

test("PR 상태를 하나라도 읽지 못하면 아무 기록도 지우지 않는다", async (t) => {
    const world = await previewWorld(t, { 42: pullRequest({ state: "closed" }), 7: null });
    await assert.rejects(world.runWorkflow("schedule"), { code: 1 });
    assert.deepEqual(await world.recordedPrNumbers(), ["42", "7"]);
});

test("라벨을 뗀 이벤트는 그사이 라벨이 다시 붙었어도 그 PR의 기록만 지운다", async (t) => {
    const world = await previewWorld(t, { 7: pullRequest(), 42: pullRequest(), 43: pullRequest({ state: "closed" }) });
    await world.runWorkflow("pull_request", {
        action: "unlabeled", label: { name: "preview" }, pull_request: { ...pullRequest({ labels: [] }), number: 42 },
    });
    assert.deepEqual(await world.recordedPrNumbers(), ["43", "7"]);
});

test("다른 라벨을 뗀 이벤트는 기록을 지우지 않는다", () => {
    const event = { action: "unlabeled", label: { name: "bug" }, pull_request: pullRequest() };
    assert.equal(isTarget({ repository: REPOSITORY, event_name: "pull_request", event }), false);
});
