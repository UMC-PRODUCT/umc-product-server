import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import test from "node:test";
import { checkRepository, MIGRATION_DIRECTORY } from "./check-flyway-migration-order.mjs";

function git(root, ...args) {
    execFileSync("git", ["-c", "user.name=Test", "-c", "user.email=test@example.invalid", ...args], { cwd: root });
}

function repositoryWith(t, files) {
    const root = mkdtempSync(join(tmpdir(), "umc-flyway-order-test-"));
    t.after(() => rmSync(root, { recursive: true, force: true }));
    mkdirSync(join(root, MIGRATION_DIRECTORY), { recursive: true });
    git(root, "init", "--quiet");
    addMigrations(root, files);
    git(root, "tag", "base");
    return root;
}

function addMigrations(root, files) {
    for (const file of files) {
        writeFileSync(join(root, MIGRATION_DIRECTORY, file), "SELECT 1;\n");
    }
    git(root, "add", ".");
    git(root, "commit", "--quiet", "-m", "migrations");
}

const BASE = ["V2026.11.27.00.00__a.sql", "V2026.12.14.21.40__b.sql", "AGENTS.md"];

test("base 최신 버전보다 낮은 새 마이그레이션을 찾는다", (t) => {
    const root = repositoryWith(t, BASE);
    addMigrations(root, ["V2026.11.27.12.00__late.sql", "V2026.12.17.21.00__ok.sql"]);
    assert.deepEqual(checkRepository(root, "base"), {
        latest: `${MIGRATION_DIRECTORY}/V2026.12.14.21.40__b.sql`,
        outOfOrder: [`${MIGRATION_DIRECTORY}/V2026.11.27.12.00__late.sql`],
    });
});

test("한글이 든 파일 이름도 버전을 읽는다", (t) => {
    const root = repositoryWith(t, ["V2026.12.14.21.40__기준.sql"]);
    addMigrations(root, ["V2026.12.01.00.00__늦음.sql"]);
    assert.deepEqual(checkRepository(root, "base"), {
        latest: `${MIGRATION_DIRECTORY}/V2026.12.14.21.40__기준.sql`,
        outOfOrder: [`${MIGRATION_DIRECTORY}/V2026.12.01.00.00__늦음.sql`],
    });
});

test("버전 조각을 글자가 아니라 숫자로 비교한다", (t) => {
    const root = repositoryWith(t, ["V2026.9.30.00.00__a.sql"]);
    addMigrations(root, ["V2026.10.1.00.00__b.sql"]);
    assert.deepEqual(checkRepository(root, "base").outOfOrder, []);
});

test("이미 있던 파일 이름을 낮은 버전으로 바꾸면 새 파일로 보고 막는다", (t) => {
    const root = repositoryWith(t, BASE);
    git(root, "mv", `${MIGRATION_DIRECTORY}/V2026.12.14.21.40__b.sql`, `${MIGRATION_DIRECTORY}/V2026.12.01.00.00__b.sql`);
    git(root, "commit", "--quiet", "-m", "rename");
    assert.deepEqual(checkRepository(root, "base").outOfOrder, [`${MIGRATION_DIRECTORY}/V2026.12.01.00.00__b.sql`]);
});

test("마이그레이션이 아닌 파일과 수정된 기존 파일은 보지 않는다", (t) => {
    const root = repositoryWith(t, BASE);
    writeFileSync(join(root, MIGRATION_DIRECTORY, "V2026.11.27.00.00__a.sql"), "SELECT 2;\n");
    addMigrations(root, ["README.md"]);
    assert.deepEqual(checkRepository(root, "base").outOfOrder, []);
});
