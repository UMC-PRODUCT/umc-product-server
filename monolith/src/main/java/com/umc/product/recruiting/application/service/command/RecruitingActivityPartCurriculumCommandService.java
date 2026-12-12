package com.umc.product.recruiting.application.service.command;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.curriculum.domain.exception.CurriculumDomainException;
import com.umc.product.curriculum.domain.exception.CurriculumErrorCode;
import com.umc.product.recruiting.application.port.in.command.ReplaceRecruitingActivityPartCurriculumUseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingActivityPartCurriculumUseCase.Info;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo.CurriculumInfo;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo.MissionInfo;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo.WorkbookInfo;
import com.umc.product.recruiting.application.port.out.ActivityPartCurriculumDraftPort;
import com.umc.product.recruiting.application.service.RecruitingActivityPartAccess;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RecruitingActivityPartCurriculumCommandService implements ReplaceRecruitingActivityPartCurriculumUseCase {

    private final RecruitingActivityPartAccess access;
    private final ActivityPartCurriculumDraftPort drafts;
    private final Clock clock;

    @Override
    public Info replace(Long memberId, Long gisuId, Long roleId, Long partId, String revision,
                        List<CurriculumInfo> curriculums) {
        var part = access.require(memberId, gisuId, roleId, partId);
        drafts.lock(partId);
        if (!drafts.read(partId).revision().equals(revision)) {
            throw new CurriculumDomainException(CurriculumErrorCode.CURRICULUM_SETTINGS_STALE);
        }
        var draft = new ActivityPartCurriculumDraftInfo(UUID.randomUUID().toString(), clock.instant(), assignIds(curriculums));
        drafts.save(partId, draft);
        return new Info(part, draft, true);
    }

    private List<CurriculumInfo> assignIds(List<CurriculumInfo> curriculums) {
        Set<UUID> ids = new HashSet<>();
        return curriculums.stream().map(curriculum -> new CurriculumInfo(
            assignId(ids, curriculum.curriculumId()), curriculum.title(),
            curriculum.workbooks().stream().map(workbook -> new WorkbookInfo(
                assignId(ids, workbook.workbookId()), workbook.title(),
                workbook.missions().stream().map(mission -> new MissionInfo(
                    assignId(ids, mission.missionId()), mission.title())).toList())).toList())).toList();
    }

    private UUID assignId(Set<UUID> ids, UUID id) {
        UUID assigned = id == null ? UUID.randomUUID() : id;
        if (!ids.add(assigned)) {
            throw new CurriculumDomainException(CurriculumErrorCode.CURRICULUM_SETTINGS_INVALID);
        }
        return assigned;
    }
}
