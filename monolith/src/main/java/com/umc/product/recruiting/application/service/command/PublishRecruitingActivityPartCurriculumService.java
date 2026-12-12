package com.umc.product.recruiting.application.service.command;

import java.time.Clock;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.curriculum.domain.exception.CurriculumDomainException;
import com.umc.product.curriculum.domain.exception.CurriculumErrorCode;
import com.umc.product.recruiting.application.port.in.command.PublishRecruitingActivityPartCurriculumUseCase;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumPublicationInfo;
import com.umc.product.recruiting.application.port.out.ActivityPartCurriculumDraftPort;
import com.umc.product.recruiting.application.port.out.ActivityPartCurriculumPublicationPort;
import com.umc.product.recruiting.application.service.RecruitingActivityPartAccess;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class PublishRecruitingActivityPartCurriculumService implements PublishRecruitingActivityPartCurriculumUseCase {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final RecruitingActivityPartAccess access;
    private final ActivityPartCurriculumDraftPort drafts;
    private final ActivityPartCurriculumPublicationPort publications;
    private final Clock clock;

    @Override
    public ActivityPartCurriculumPublicationInfo publish(Long memberId, Long gisuId, Long roleId, Long partId,
                                                        String revision) {
        access.require(memberId, gisuId, roleId, partId, true);
        drafts.lock(partId);
        return publications.findByRevision(partId, revision).orElseGet(() -> schedule(partId, revision));
    }

    private ActivityPartCurriculumPublicationInfo schedule(Long partId, String revision) {
        var draft = drafts.read(partId);
        if (!draft.revision().equals(revision)) {
            throw new CurriculumDomainException(CurriculumErrorCode.CURRICULUM_SETTINGS_STALE);
        }
        if (draft.updatedAt() == null || hasMissingTitle(draft)) {
            throw new CurriculumDomainException(CurriculumErrorCode.CURRICULUM_SETTINGS_INVALID,
                "저장한 커리큘럼과 워크북, 미션의 이름을 확인해주세요.");
        }

        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var effectiveAt = now.atZone(KOREA).toLocalDate().plusDays(1).atStartOfDay(KOREA).toInstant();
        var publication = new ActivityPartCurriculumPublicationInfo(draft, now, effectiveAt);
        publications.save(partId, publication);
        return publication;
    }

    private boolean hasMissingTitle(ActivityPartCurriculumDraftInfo draft) {
        return draft.curriculums().stream().anyMatch(curriculum -> isBlank(curriculum.title())
            || curriculum.workbooks().stream().anyMatch(workbook -> isBlank(workbook.title())
                || workbook.missions().stream().anyMatch(mission -> isBlank(mission.title()))));
    }

    private boolean isBlank(String title) {
        return title == null || title.isBlank();
    }
}
