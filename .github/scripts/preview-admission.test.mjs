import assert from "node:assert/strict";
import { mkdtempSync, readFileSync, rmSync, symlinkSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import test, { after } from "node:test";
import { fileURLToPath } from "node:url";
import { previewReleasePath } from "./update-preview-release.mjs";

// 자리 판정 여부는 job의 `if`가 정한다. 사본을 두면 YAML만 바뀐 회귀를 놓치므로 원문을 실행한다.
const readWorkflow = (name) => readFileSync(new URL(`../workflows/${name}`, import.meta.url), "utf8");
const publishWorkflow = readWorkflow("publish-preview.yml");
const cleanupWorkflow = readWorkflow("preview-release-cleanup.yml");

const workspace = mkdtempSync(join(tmpdir(), "umc-preview-admission-test-"));
symlinkSync(fileURLToPath(new URL("../..", import.meta.url)), join(workspace, "backend"));
after(() => rmSync(workspace, { recursive: true, force: true }));

const REPOSITORY = "UMC-PRODUCT/umc-product-server";
const PR_NUMBER = 42;
const RELEASE_PATH = previewReleasePath(String(PR_NUMBER));

// `key:`의 한 줄 값이나, 그 아래 더 깊게 들여쓴 블록을 돌려준다.
function yamlValue(text, indent, key) {
    const [, inline, block] = new RegExp(`^ {${indent}}${key}:(.*)\\n((?: {${indent + 1}}.*\\n|\\n)*)`, "m").exec(text) ?? [];
    return inline?.replace(/^ [>|]-?$/, "").trim() || block;
}

function readJob(workflow, name) {
    const text = yamlValue(workflow, 2, name);
    assert.ok(text, `${name} job이 workflow에 없다`);
    return { text, needs: yamlValue(text, 4, "needs")?.match(/[a-z][\w-]*/g) ?? [], condition: yamlValue(text, 4, "if") ?? "true" };
}

function evaluate(condition, event, needs) {
    const script = condition.replaceAll(".labels.*.name", ".labels.map(label => label.name)");
    return new Function("github", "needs", "contains", "cancelled", `return Boolean(${script});`)(
        { repository: REPOSITORY, event }, needs, (list, item) => list.includes(item), () => false,
    );
}

const eventTypes = yamlValue(publishWorkflow, 4, "types").match(/\w+/g);
const JOB_NAMES = ["author", "admit", "build", "publish", "update-infra"];
const jobs = Object.fromEntries(JOB_NAMES.map((name) => [name, readJob(publishWorkflow, name)]));
const ancestorsOf = (name) => jobs[name].needs.flatMap((need) => [need, ...ancestorsOf(need)]);

const AsyncFunction = (async () => {}).constructor;
const admitScript = yamlValue(jobs.admit.text, 10, "script");

function previewWorld({ otherPreviewPrs = [], released = false, headMigrations = ["V2026.01.01.00.00__init.sql"], infraError } = {}) {
    const pr = {
        number: PR_NUMBER, state: "open", labels: [], base: { ref: "develop" },
        head: { sha: "first", repo: { full_name: REPOSITORY } },
    };
    const world = { pr, comments: [], release: released ? "first" : null };

    const github = {
        paginate: async (method, parameters) => (await method(parameters)).data,
        rest: {
            pulls: { list: async () => ({ data: [pr, ...otherPreviewPrs.map((number) => ({ number, labels: [{ name: "preview" }] }))] }) },
            issues: {
                listComments: async () => ({ data: world.comments }),
                createComment: async ({ body }) => world.comments.push({ id: 1, user: { type: "Bot" }, body }),
                updateComment: async ({ body }) => { world.comments[0].body = body; },
                removeLabel: async ({ name }) => { pr.labels = pr.labels.filter((label) => label.name !== name); },
            },
            repos: {
                getContent: async ({ owner, repo, path, ref }) => {
                    if (repo === "umc-product-infra") {
                        if (infraError || owner !== "UMC-PRODUCT" || path !== RELEASE_PATH || !world.release) {
                            throw Object.assign(new Error("infra"), { status: infraError ?? 404 });
                        }
                        return { data: {} };
                    }
                    const names = ref === "develop" ? ["V2026.01.01.00.00__init.sql"] : headMigrations;
                    return { data: names.map((name) => ({ type: "file", name })) };
                },
            },
        },
    };

    const runners = {
        author: async () => ({ allowed: "true" }),
        admit: async (event) => {
            const outputs = {};
            const core = { setOutput: (name, value) => { outputs[name] = value; } };
            await new AsyncFunction("github", "context", "core", "process", admitScript)(
                github, { payload: event }, core, { env: { GITHUB_WORKSPACE: workspace } },
            );
            return outputs;
        },
        build: async () => ({}),
        publish: async () => ({ eligible: "true" }),
        "update-infra": async (event) => {
            world.release = event.pull_request.head.sha;
            return {};
        },
    };

    world.addLabel = (name) => pr.labels.push({ name });
    world.pushCommit = (sha) => { pr.head = { ...pr.head, sha }; };

    // GitHub 규칙: `if`에 상태 함수가 없으면 건너뛰거나 실패한 상위 job이 하나라도 있을 때 그 job도 건너뛴다.
    world.runWorkflow = async (action, { label, cancelledAfter } = {}) => {
        assert.ok(eventTypes.includes(action), `${action} 이벤트가 workflow를 시작하지 않는다`);
        const event = structuredClone({ action, label: label && { name: label }, pull_request: pr });
        const needs = {};
        for (const name of JOB_NAMES) {
            const { condition } = jobs[name];
            const directNeeds = Object.fromEntries(jobs[name].needs.map((need) => [need, needs[need]]));
            const reached = condition.includes("cancelled()")
                || ancestorsOf(name).every((ancestor) => needs[ancestor].result === "success");
            needs[name] = { result: "skipped", outputs: {} };
            if (reached && evaluate(condition, event, directNeeds)) {
                try {
                    needs[name] = { outputs: await runners[name](event), result: "success" };
                } catch (error) {
                    if (!error.status) {
                        throw error;
                    }
                    needs[name] = { outputs: {}, result: "failure" };
                }
            }
            if (name === cancelledAfter) {
                break;
            }
        }
        return Object.fromEntries(Object.entries(needs).map(([name, { result }]) => [name, result]));
    };

    world.removePreviewLabel = async () => {
        pr.labels = pr.labels.filter((label) => label.name !== "preview");
        const event = structuredClone({ action: "unlabeled", label: { name: "preview" }, pull_request: pr });
        if (evaluate(readJob(cleanupWorkflow, "remove-release").condition, event, {})) {
            world.release = null;
        }
        return world.runWorkflow("unlabeled", { label: "preview" });
    };
    return world;
}

const ALL_SUCCEEDED = Object.fromEntries(JOB_NAMES.map((name) => [name, "success"]));
const previewLabels = (world) => world.pr.labels.filter((label) => label.name === "preview").length;

for (const [title, action, options] of [
    ["새 커밋", "synchronize"],
    ["다른 라벨", "labeled", { label: "bug" }],
    ["라벨을 단 채 연 PR의 opened", "opened"],
    ["닫았다 다시 열기", "reopened"],
    ["base를 develop으로 바꾸기", "edited"],
]) {
    test(`라벨 실행이 판정 전에 취소되어도 뒤이은 ${title} 실행이 판정해, 자리가 없으면 빌드하지 않는다`, async () => {
        const world = previewWorld({ otherPreviewPrs: [7, 8] });
        world.addLabel("preview");
        await world.runWorkflow("labeled", { label: "preview", cancelledAfter: "author" });
        const result = await world.runWorkflow(action, options);
        assert.equal(result.build, "skipped");
        assert.equal(world.release, null);
        assert.equal(previewLabels(world), 0);
        assert.match(world.comments[0].body, /Preview 자리 없음/);
    });
}

test("라벨 실행이 판정 전에 취소되어도 자리가 있으면 새 커밋 실행이 판정하고 배포한다", async () => {
    const world = previewWorld({ otherPreviewPrs: [7] });
    world.addLabel("preview");
    await world.runWorkflow("labeled", { label: "preview", cancelledAfter: "author" });
    world.pushCommit("second");
    assert.deepEqual(await world.runWorkflow("synchronize"), ALL_SUCCEEDED);
    assert.equal(world.release, "second");
    assert.match(world.comments[0].body, /Preview 자리 배정/);
});

test("자리를 받고 첫 빌드 중에 새 커밋을 올리면 새 커밋이 배포된다", async () => {
    const world = previewWorld({ otherPreviewPrs: [7] });
    world.addLabel("preview");
    await world.runWorkflow("labeled", { label: "preview", cancelledAfter: "admit" });
    world.pushCommit("second");
    assert.deepEqual(await world.runWorkflow("synchronize"), ALL_SUCCEEDED);
    assert.equal(world.release, "second");
    assert.equal(world.comments.length, 1);
});

test("라벨을 붙이면 자리와 마이그레이션을 판정하고 배포한다", async () => {
    const world = previewWorld({ otherPreviewPrs: [7] });
    world.addLabel("preview");
    assert.deepEqual(await world.runWorkflow("labeled", { label: "preview" }), ALL_SUCCEEDED);
    assert.equal(world.release, "first");
});

test("이미 배포된 PR의 새 커밋은 develop 마이그레이션이 없어도 라벨을 지키고 다시 배포된다", async () => {
    const world = previewWorld({ otherPreviewPrs: [7, 8], released: true, headMigrations: [] });
    world.addLabel("preview");
    world.pushCommit("second");
    assert.deepEqual(await world.runWorkflow("synchronize"), ALL_SUCCEEDED);
    assert.equal(world.release, "second");
    assert.equal(previewLabels(world), 1);
    assert.deepEqual(world.comments, []);
});

test("라벨을 새로 붙이면 배포 기록이 남아 있어도 다시 판정한다", async () => {
    const world = previewWorld({ released: true, headMigrations: [] });
    world.addLabel("preview");
    assert.equal((await world.runWorkflow("labeled", { label: "preview" })).build, "skipped");
    assert.equal(previewLabels(world), 0);
    assert.match(world.comments[0].body, /develop 마이그레이션 반영 필요/);
});

test("라벨을 떼어 배포 기록이 지워진 뒤에는, 다시 붙인 실행이 취소돼도 다음 커밋에서 자리를 다시 판정한다", async () => {
    const world = previewWorld({ otherPreviewPrs: [7, 8], released: true });
    world.addLabel("preview");
    assert.equal((await world.removePreviewLabel()).build, "skipped");
    assert.equal(world.release, null);
    world.addLabel("preview");
    await world.runWorkflow("labeled", { label: "preview", cancelledAfter: "author" });
    world.pushCommit("second");
    assert.equal((await world.runWorkflow("synchronize")).build, "skipped");
    assert.equal(world.release, null);
});

test("배포 기록을 읽지 못하면 빌드하지 않는다", async () => {
    const world = previewWorld({ released: true, infraError: 500 });
    world.addLabel("preview");
    const result = await world.runWorkflow("synchronize");
    assert.equal(result.admit, "failure");
    assert.equal(result.build, "skipped");
});
