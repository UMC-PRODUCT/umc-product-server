package com.umc.product.recruiting.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.hibernate.Hibernate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingRoundConfiguration;
import com.umc.product.recruiting.domain.RecruitingSeason;
import com.umc.product.support.PersistenceAdapterTest;

@PersistenceAdapterTest
@Import({
    RecruitingSeasonPersistenceAdapter.class,
    RecruitingRoundPersistenceAdapter.class,
    RecruitingApplicationFormPersistenceAdapter.class
})
class RecruitingApplicationFormPersistenceAdapterTest {

    @Autowired
    TestEntityManager em;
    @Autowired
    RecruitingSeasonPersistenceAdapter seasonAdapter;
    @Autowired
    RecruitingRoundPersistenceAdapter roundAdapter;
    @Autowired
    RecruitingApplicationFormPersistenceAdapter formAdapter;

    @Test
    @DisplayName("회차 ID로 지원 양식을 회차·시즌까지 읽고, 삭제된 회차와 양식 없는 회차는 비어 있다")
    void findActiveByRoundId() {
        RecruitingSeason season = seasonAdapter.save(RecruitingSeason.create(21L, 210L));
        RecruitingRound live = roundAdapter.save(RecruitingRound.createRegular(season, "본모집", configuration()));
        RecruitingRound deleted = roundAdapter.save(
            RecruitingRound.createAdditional(season, 1, "추가모집 1차", configuration()));
        RecruitingRound withoutForm = roundAdapter.save(
            RecruitingRound.createAdditional(season, 2, "추가모집 2차", configuration()));
        formAdapter.save(RecruitingApplicationForm.create(live, 901L));
        formAdapter.save(RecruitingApplicationForm.create(deleted, 902L));
        deleted.delete(Instant.parse("2026-08-16T00:00:00Z"));
        roundAdapter.save(deleted);
        em.flush();
        em.clear();

        Optional<RecruitingApplicationForm> found = formAdapter.findActiveByRoundId(live.getId());

        assertThat(found).hasValueSatisfying(form -> {
            assertThat(form.getFormId()).isEqualTo(901L);
            assertThat(Hibernate.isInitialized(form.getRound())).isTrue();
            assertThat(Hibernate.isInitialized(form.getRound().getSeason())).isTrue();
            assertThat(form.getRound().getSeason().getSchoolId()).isEqualTo(210L);
        });
        assertThat(formAdapter.findActiveByRoundId(deleted.getId())).isEmpty();
        assertThat(formAdapter.findActiveByRoundId(withoutForm.getId())).isEmpty();
    }

    @Test
    @DisplayName("시즌의 지원 양식만 회차·시즌까지 읽고, 삭제된 회차·양식 없는 회차·다른 시즌은 빠진다")
    void listActiveBySeasonId() {
        RecruitingSeason season = seasonAdapter.save(RecruitingSeason.create(22L, 220L));
        RecruitingSeason otherSeason = seasonAdapter.save(RecruitingSeason.create(22L, 221L));
        RecruitingRound live = roundAdapter.save(RecruitingRound.createRegular(season, "본모집", configuration()));
        RecruitingRound deleted = roundAdapter.save(
            RecruitingRound.createAdditional(season, 1, "추가모집 1차", configuration()));
        roundAdapter.save(RecruitingRound.createAdditional(season, 2, "추가모집 2차", configuration()));
        RecruitingRound other = roundAdapter.save(
            RecruitingRound.createRegular(otherSeason, "다른 학교 본모집", configuration()));
        formAdapter.save(RecruitingApplicationForm.create(live, 911L));
        formAdapter.save(RecruitingApplicationForm.create(deleted, 912L));
        formAdapter.save(RecruitingApplicationForm.create(other, 913L));
        deleted.delete(Instant.parse("2026-08-16T00:00:00Z"));
        roundAdapter.save(deleted);
        em.flush();
        em.clear();

        List<RecruitingApplicationForm> forms = formAdapter.listActiveBySeasonId(season.getId());

        assertThat(forms).extracting(RecruitingApplicationForm::getFormId).containsExactly(911L);
        assertThat(Hibernate.isInitialized(forms.get(0).getRound().getSeason())).isTrue();
    }

    private RecruitingRoundConfiguration configuration() {
        return RecruitingRoundConfiguration.of(
            List.of(ChallengerTrack.PLAN, ChallengerTrack.DESIGN),
            true,
            Instant.parse("2026-08-01T00:00:00Z"),
            Instant.parse("2026-08-08T00:00:00Z"),
            Instant.parse("2026-08-10T00:00:00Z"),
            false,
            null,
            null,
            Instant.parse("2026-08-16T00:00:00Z"),
            null,
            "안내",
            "contact"
        );
    }
}
