package com.umc.product.support.fixture;

import java.util.List;

import org.springframework.stereotype.Component;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.application.port.out.SaveRecruitingSeasonPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingSeasonTrackQuotaPort;
import com.umc.product.recruiting.domain.RecruitingSeason;
import com.umc.product.recruiting.domain.RecruitingSeasonTrackQuota;

@Component
public class RecruitingSeasonFixture extends FixtureSupport {

    private final SaveRecruitingSeasonPort saveSeasonPort;
    private final SaveRecruitingSeasonTrackQuotaPort saveQuotaPort;

    public RecruitingSeasonFixture(
        SaveRecruitingSeasonPort saveSeasonPort,
        SaveRecruitingSeasonTrackQuotaPort saveQuotaPort
    ) {
        this.saveSeasonPort = saveSeasonPort;
        this.saveQuotaPort = saveQuotaPort;
    }

    public RecruitingSeason 리크루팅_시즌(Long gisuId, Long schoolId) {
        return saveSeasonPort.save(RecruitingSeason.create(gisuId, schoolId));
    }

    public RecruitingSeason TO설정(Long gisuId, Long schoolId, int plan, int design, int webPe, int mobilePe) {
        RecruitingSeason season = saveSeasonPort.save(RecruitingSeason.create(gisuId, schoolId));
        saveQuotaPort.saveAll(List.of(
            RecruitingSeasonTrackQuota.create(season, ChallengerTrack.PLAN, plan),
            RecruitingSeasonTrackQuota.create(season, ChallengerTrack.DESIGN, design),
            RecruitingSeasonTrackQuota.create(season, ChallengerTrack.WEB_PRODUCT_ENGINEER, webPe),
            RecruitingSeasonTrackQuota.create(season, ChallengerTrack.MOBILE_PRODUCT_ENGINEER, mobilePe)
        ));
        return season;
    }
}
