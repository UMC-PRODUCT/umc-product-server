import { execFileSync } from "node:child_process";
import { basename, resolve } from "node:path";
import { fileURLToPath } from "node:url";

export const MIGRATION_DIRECTORY = "monolith/src/main/resources/db/migration";

const VERSIONED_MIGRATION = /^V([0-9]+(?:[._][0-9]+)*)__.+\.sql$/;

export function parseVersion(fileName) {
    const match = VERSIONED_MIGRATION.exec(basename(fileName));
    return match ? match[1].split(/[._]/).map(Number) : null;
}

export function compareVersions(left, right) {
    for (let i = 0; i < Math.max(left.length, right.length); i++) {
        const difference = (left[i] ?? 0) - (right[i] ?? 0);
        if (difference !== 0) {
            return difference;
        }
    }
    return 0;
}

// dev·prod 는 out-of-order=false 라, 이미 적용된 최신 버전보다 낮은 새 마이그레이션이 있으면 서버가 뜨지 못한다.
export function findOutOfOrderMigrations(baseFiles, addedFiles) {
    const latest = baseFiles
        .map((file) => ({ file, version: parseVersion(file) }))
        .filter(({ version }) => version)
        .reduce((max, entry) => (!max || compareVersions(entry.version, max.version) > 0 ? entry : max), null);
    if (!latest) {
        return { latest: null, outOfOrder: [] };
    }
    const outOfOrder = addedFiles.filter((file) => {
        const version = parseVersion(file);
        return version && compareVersions(version, latest.version) <= 0;
    });
    return { latest: latest.file, outOfOrder };
}

function gitLines(args, cwd) {
    return execFileSync("git", ["-c", "core.quotePath=false", ...args], { cwd, encoding: "utf8" }).split("\n").filter(Boolean);
}

export function checkRepository(repository, baseRef) {
    const baseFiles = gitLines(["ls-tree", "--name-only", baseRef, `${MIGRATION_DIRECTORY}/`], repository);
    const addedFiles = gitLines(
        ["diff", "--no-renames", "--diff-filter=A", "--name-only", baseRef, "HEAD", "--", MIGRATION_DIRECTORY],
        repository,
    );
    return findOutOfOrderMigrations(baseFiles, addedFiles);
}

function main() {
    const [baseRef, ...extra] = process.argv.slice(2);
    if (!baseRef || extra.length) {
        throw new Error("usage: check-flyway-migration-order.mjs <base-ref>");
    }
    const { latest, outOfOrder } = checkRepository(process.cwd(), baseRef);
    if (outOfOrder.length) {
        console.error(`base 브랜치의 최신 마이그레이션: ${basename(latest)}`);
        console.error("이보다 버전이 같거나 낮은 새 마이그레이션이 있습니다. 파일 이름의 버전을 지금 시각으로 바꿔 주세요.");
        for (const file of outOfOrder) {
            console.error(`  - ${file}`);
        }
        process.exit(1);
    }
    console.log(`새 마이그레이션 버전이 모두 ${latest ? basename(latest) : "base"}보다 뒤에 있습니다.`);
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
    main();
}
