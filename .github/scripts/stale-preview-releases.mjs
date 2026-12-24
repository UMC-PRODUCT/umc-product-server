import { readdirSync } from "node:fs";
import { resolve } from "node:path";

// infra의 argocd/applications/preview/applicationset.yaml이 PR을 고르는 조건과 같아야 한다.
function isPreviewTarget(pr) {
    return pr.state === "open" && pr.base.ref === "develop" && pr.labels.some((label) => label.name === "preview");
}

async function getPullRequest(prNumber) {
    const { GITHUB_API_URL, GITHUB_TOKEN } = process.env;
    const response = await fetch(`${GITHUB_API_URL}/repos/UMC-PRODUCT/umc-product-server/pulls/${prNumber}`, {
        headers: { Accept: "application/vnd.github+json", Authorization: `Bearer ${GITHUB_TOKEN}` },
    });
    if (!response.ok) {
        throw new Error(`Cannot read PR ${prNumber}: HTTP ${response.status}`);
    }
    return response.json();
}

const [repository] = process.argv.slice(2);
for (const name of readdirSync(resolve(repository, "argocd/preview-releases"))) {
    const prNumber = /^pr-([1-9][0-9]*)\.json$/.exec(name)?.[1];
    if (prNumber && !isPreviewTarget(await getPullRequest(prNumber))) {
        console.log(prNumber);
    }
}
