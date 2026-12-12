package com.umc.product.recruiting.application.service.query;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.recruiting.application.port.in.query.GetRecruitingActivityPartCurriculumUseCase;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo;
import com.umc.product.recruiting.application.port.out.ActivityPartCurriculumDraftPort;
import com.umc.product.recruiting.application.port.out.ActivityPartCurriculumPublicationPort;
import com.umc.product.recruiting.application.service.RecruitingActivityPartAccess;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecruitingActivityPartCurriculumQueryService implements GetRecruitingActivityPartCurriculumUseCase {

    private final RecruitingActivityPartAccess access;
    private final ActivityPartCurriculumDraftPort drafts;
    private final ActivityPartCurriculumPublicationPort publications;
    private final Clock clock;

    @Override
    public Info get(Long memberId, Long gisuId, Long roleId, Long partId) {
        var selection = access.require(memberId, gisuId, roleId, partId, false);
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var versions = publications.listCurrentAndPending(partId, now);
        var current = versions.stream().filter(version -> !version.effectiveAt().isAfter(now)).findFirst().orElse(null);
        if (selection.canEdit()) {
            var pending = versions.stream().filter(version -> version.effectiveAt().isAfter(now)).findFirst().orElse(null);
            return new Info(selection.part(), drafts.read(partId), true, current, pending);
        }
        var visible = current == null ? ActivityPartCurriculumDraftInfo.empty() : current.snapshot();
        return new Info(selection.part(), visible, false, current, null);
    }
}
