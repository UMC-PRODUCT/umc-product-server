import { execFileSync } from "node:child_process";
import { appendFileSync } from "node:fs";
import { resolve } from "node:path";
import { fileURLToPath } from "node:url";

const TREE_PATTERN = /^[a-f0-9]{40}$/;

export function artifactName(tree) {
    if (!TREE_PATTERN.test(tree)) {
        throw new Error("tree must be a 40-character lowercase git tree SHA");
    }
    return `verified-tree-${tree}`;
}

// fork PR은 workflow를 고쳐 표식을 만들 수 있으므로 이 저장소의 브랜치에서 남긴 표식만 믿는다.
export function findVerifiedRunId(artifacts, name) {
    const trusted = artifacts.find(
        (artifact) =>
            artifact.name === name &&
            artifact.expired === false &&
            Number.isInteger(artifact.workflow_run?.repository_id) &&
            artifact.workflow_run.repository_id === artifact.workflow_run.head_repository_id,
    );
    return trusted ? trusted.workflow_run.id : null;
}

// 조회에 실패하면 배포를 막지 않고 전체 검증으로 되돌아간다.
export function lookUp(tree, listArtifacts) {
    const name = artifactName(tree);
    try {
        return { name, runId: findVerifiedRunId(listArtifacts(name), name), error: null };
    } catch (error) {
        return { name, runId: null, error };
    }
}

function listArtifactsWithGh(name) {
    const response = execFileSync(
        "gh",
        ["api", `repos/${process.env.GITHUB_REPOSITORY}/actions/artifacts?per_page=100&name=${name}`],
        { encoding: "utf8", timeout: 30_000 },
    );
    return JSON.parse(response).artifacts;
}

function main() {
    const tree = execFileSync("git", ["rev-parse", "HEAD^{tree}"], { encoding: "utf8" }).trim();
    const { name, runId, error } = lookUp(tree, listArtifactsWithGh);
    if (error) {
        console.log(`::warning::검증 표식을 조회하지 못해 전체 검증을 실행합니다. ${error.message.split("\n")[0]}`);
    }
    const summary = runId
        ? `이 코드는 [이전 실행](${process.env.GITHUB_SERVER_URL}/${process.env.GITHUB_REPOSITORY}/actions/runs/${runId})에서 전체 검증을 통과해 테스트를 생략합니다.`
        : "이 코드의 검증 표식이 없어 전체 검증을 실행합니다.";
    console.log(summary);
    appendFileSync(process.env.GITHUB_STEP_SUMMARY, `${summary}\n`);
    appendFileSync(process.env.GITHUB_OUTPUT, `artifact=${name}\nverified=${runId !== null}\n`);
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
    main();
}
