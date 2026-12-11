package com.umc.product.test.domain.startingline;

import static com.umc.product.common.domain.enums.ChallengerPart.DESIGN;
import static com.umc.product.common.domain.enums.ChallengerPart.MOBILE_PRODUCT_ENGINEER;
import static com.umc.product.common.domain.enums.ChallengerPart.WEB_PRODUCT_ENGINEER;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.test.domain.roster.QaCastFixtures;
import com.umc.product.test.domain.roster.RehearsalCast;
import com.umc.product.test.domain.roster.RosterKey;

@DisplayName("출발선 TO 배분")
class QuotaApportionmentTest {

    private final RehearsalCast cast = QaCastFixtures.cast();

    @Test
    @DisplayName("봇 인원이 중앙 확정 인원의 남은 자리보다 많으면 남은 자리까지만 나누고, 확정 인원이 없는 파트는 그대로 둔다")
    void capsHeadcountByRemainingPopulation() {
        Map<ChallengerPart, Integer> headcount = Map.of(WEB_PRODUCT_ENGINEER, 54, MOBILE_PRODUCT_ENGINEER, 18,
            DESIGN, 12);

        Map<ChallengerPart, Integer> capped = QuotaApportionment.withinPopulation(headcount,
            Map.of(WEB_PRODUCT_ENGINEER, 51, MOBILE_PRODUCT_ENGINEER, 30));

        assertThat(capped).containsExactlyInAnyOrderEntriesOf(Map.of(WEB_PRODUCT_ENGINEER, 51,
            MOBILE_PRODUCT_ENGINEER, 18, DESIGN, 12));
    }

    @Test
    @DisplayName("지부마다 개발 파트 TO 합계는 매칭 인원 전부이고 프로젝트마다 디자인 1명과 개발 파트 하나다")
    void totalsCoverEveryEngineerAndEveryProjectHasOneDesignerAndOneEngineerPart() {
        for (String chapter : cast.chapters()) {
            StartingLinePlan plan = cast.startingLine(chapter);
            Map<ChallengerPart, Integer> headcount = cast.matchingHeadcount(chapter);
            int projects = plan.owners().size();

            Map<RosterKey, ProjectQuota> quotas = QuotaApportionment.apportion(headcount, plan.owners());

            assertThat(quotas.keySet()).containsExactlyElementsOf(plan.owners());
            Map<ChallengerPart, Integer> totals = totals(quotas);
            assertThat(totals.get(DESIGN)).as(chapter).isEqualTo(projects);
            for (ChallengerPart part : List.of(WEB_PRODUCT_ENGINEER, MOBILE_PRODUCT_ENGINEER)) {
                assertThat(totals.getOrDefault(part, 0)).as(chapter + " " + part)
                    .isEqualTo(headcount.get(part));
            }
            assertThat(quotas.values()).allSatisfy(quota -> {
                assertThat(quota.entries()).containsEntry(DESIGN, 1).hasSize(2);
                assertThat(quota.engineer()).isPositive();
            });
        }
    }

    @Test
    @DisplayName("캥거루는 프로젝트 11개에 디자인 11, Web 54, Mobile 19를 나눈다")
    void kangarooTotals() {
        StartingLinePlan plan = cast.startingLine("캥거루");

        Map<ChallengerPart, Integer> totals = totals(
            QuotaApportionment.apportion(cast.matchingHeadcount("캥거루"), plan.owners()));

        assertThat(cast.matchingHeadcount("캥거루"))
            .containsExactlyInAnyOrderEntriesOf(
                Map.of(DESIGN, 12, WEB_PRODUCT_ENGINEER, 54, MOBILE_PRODUCT_ENGINEER, 19));
        assertThat(totals).containsExactlyInAnyOrderEntriesOf(
            Map.of(DESIGN, 11, WEB_PRODUCT_ENGINEER, 54, MOBILE_PRODUCT_ENGINEER, 19));
    }

    @Test
    @DisplayName("같은 입력이면 같은 배분이 나온다")
    void deterministic() {
        StartingLinePlan plan = cast.startingLine("쿼카");
        Map<ChallengerPart, Integer> headcount = cast.matchingHeadcount("쿼카");

        assertThat(QuotaApportionment.apportion(headcount, plan.owners()))
            .isEqualTo(QuotaApportionment.apportion(headcount, plan.owners()));
    }

    @Test
    @DisplayName("한 개발 파트 인원이 0이면 모든 프로젝트가 다른 개발 파트를 쓴다")
    void skewedHeadcountUsesOnlyAvailableEngineerPart() {
        List<RosterKey> owners = List.of(RosterKey.of("hongiksj", 1), RosterKey.of("hongiksj", 2));

        Map<RosterKey, ProjectQuota> quotas = QuotaApportionment.apportion(
            Map.of(DESIGN, 12, WEB_PRODUCT_ENGINEER, 6, MOBILE_PRODUCT_ENGINEER, 0), owners);

        assertThat(quotas.values()).extracting(ProjectQuota::engineerPart).containsOnly(WEB_PRODUCT_ENGINEER);
        assertThat(totals(quotas)).containsEntry(DESIGN, 2).containsEntry(WEB_PRODUCT_ENGINEER, 6);
    }

    private static Map<ChallengerPart, Integer> totals(Map<RosterKey, ProjectQuota> quotas) {
        Map<ChallengerPart, Integer> totals = new EnumMap<>(ChallengerPart.class);
        quotas.values().forEach(quota -> quota.entries()
            .forEach((part, value) -> totals.merge(part, value, Integer::sum)));
        return totals;
    }
}
