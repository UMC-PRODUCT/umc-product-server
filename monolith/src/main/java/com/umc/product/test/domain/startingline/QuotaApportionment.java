package com.umc.product.test.domain.startingline;

import static com.umc.product.common.domain.enums.ChallengerPart.MOBILE_PRODUCT_ENGINEER;
import static com.umc.product.common.domain.enums.ChallengerPart.WEB_PRODUCT_ENGINEER;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.test.domain.rehearsal.SeedHash;
import com.umc.product.test.domain.roster.RosterKey;

public final class QuotaApportionment {

    private QuotaApportionment() {
    }

    /**
     * 봇 인원이 중앙 확정 인원보다 많으면 TO가 확정 인원을 넘어 프로젝트 공개가 막히므로 남은 인원까지만 나눈다.
     */
    public static Map<ChallengerPart, Integer> withinPopulation(
        Map<ChallengerPart, Integer> headcount, Map<ChallengerPart, Integer> remainingPopulation
    ) {
        Map<ChallengerPart, Integer> capped = new HashMap<>(headcount);
        remainingPopulation.forEach((part, remaining) -> capped.computeIfPresent(part,
            (key, count) -> Math.min(count, remaining)));
        return capped;
    }

    /**
     * @return PO별 TO, owners 순서
     */
    public static Map<RosterKey, ProjectQuota> apportion(
        Map<ChallengerPart, Integer> headcount, List<RosterKey> owners
    ) {
        int projects = owners.size();
        Map<RosterKey, ProjectQuota> result = new LinkedHashMap<>();
        if (projects == 0) {
            return result;
        }
        int web = headcount.getOrDefault(WEB_PRODUCT_ENGINEER, 0);
        int mobile = headcount.getOrDefault(MOBILE_PRODUCT_ENGINEER, 0);
        int mobileProjects = mobileProjectCount(projects, web, mobile);
        if (projects - mobileProjects > web) {
            throw new IllegalStateException("Web PE TO가 프로젝트 수보다 적습니다: web=" + web + ", mobile=" + mobile
                + ", projects=" + projects);
        }

        List<RosterKey> hashed = owners.stream()
            .sorted(Comparator.comparingDouble(QuotaApportionment::engineerPartOrder)
                .thenComparing(RosterKey::toString))
            .toList();
        List<RosterKey> mobileOwners = hashed.subList(0, mobileProjects);
        List<RosterKey> webOwners = hashed.subList(mobileProjects, projects);
        Map<RosterKey, Integer> webShares = split(web, webOwners);
        Map<RosterKey, Integer> mobileShares = split(mobile, mobileOwners);

        for (RosterKey owner : owners) {
            ProjectQuota quota = mobileShares.containsKey(owner)
                ? new ProjectQuota(MOBILE_PRODUCT_ENGINEER, mobileShares.get(owner))
                : new ProjectQuota(WEB_PRODUCT_ENGINEER, webShares.get(owner));
            result.put(owner, quota);
        }
        return result;
    }

    private static double engineerPartOrder(RosterKey owner) {
        return SeedHash.unit(SeedHash.FIXED_SEED, SeedHash.Purpose.ENGINEER_PART, owner.toString());
    }

    private static int mobileProjectCount(int projects, int web, int mobile) {
        if (mobile == 0) {
            return 0;
        }
        if (web == 0) {
            return Math.min(projects, mobile);
        }
        int byRatio = (int) Math.round((double) projects * mobile / (web + mobile));
        int bounded = Math.max(1, Math.min(projects - 1, byRatio));
        return Math.min(bounded, mobile);
    }

    private static Map<RosterKey, Integer> split(int total, List<RosterKey> owners) {
        Map<RosterKey, Integer> shares = new HashMap<>();
        if (owners.isEmpty()) {
            return shares;
        }
        int base = total / owners.size();
        int extra = total % owners.size();
        for (int index = 0; index < owners.size(); index++) {
            shares.put(owners.get(index), base + (index < extra ? 1 : 0));
        }
        return shares;
    }
}
