package com.umc.product.recruiting.application.service.command;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.curriculum.domain.exception.CurriculumDomainException;
import com.umc.product.curriculum.domain.exception.CurriculumErrorCode;
import com.umc.product.recruiting.application.port.in.command.ReplaceRecruitingActivityPartCurriculumUseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingActivityPartCurriculumUseCase;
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
    private final GetRecruitingActivityPartCurriculumUseCase query;

    @Override
    public Info replace(Long memberId, Long gisuId, Long roleId, Long partId, String revision,
                        List<CurriculumInfo> curriculums) {
        access.require(memberId, gisuId, roleId, partId, true);
        drafts.lock(partId);
        var previous = drafts.read(partId);
        if (!previous.revision().equals(revision)) {
            throw new CurriculumDomainException(CurriculumErrorCode.CURRICULUM_SETTINGS_STALE);
        }
        var draft = new ActivityPartCurriculumDraftInfo(UUID.randomUUID().toString(), clock.instant(), assignIds(curriculums, previous.curriculums()));
        drafts.save(partId, draft);
        return query.get(memberId, gisuId, roleId, partId);
    }

    private List<CurriculumInfo> assignIds(List<CurriculumInfo> curriculums, List<CurriculumInfo> previous) {
        Set<UUID> ids = new HashSet<>();
        var existing = byId(previous, CurriculumInfo::curriculumId);
        return curriculums.stream().map(curriculum -> {
            UUID id = assignId(ids, curriculum.curriculumId(), existing.keySet());
            var old = existing.get(id);
            var workbooks = assignWorkbooks(ids, curriculum.workbooks(), old == null ? List.of() : old.workbooks());
            return new CurriculumInfo(id, curriculum.title(), workbooks);
        }).toList();
    }

    private List<WorkbookInfo> assignWorkbooks(Set<UUID> ids, List<WorkbookInfo> workbooks, List<WorkbookInfo> previous) {
        var existing = byId(previous, WorkbookInfo::workbookId);
        return workbooks.stream().map(workbook -> {
            UUID id = assignId(ids, workbook.workbookId(), existing.keySet());
            var old = existing.get(id);
            var oldMissions = old == null ? List.<MissionInfo>of() : old.missions();
            var allowed = byId(oldMissions, MissionInfo::missionId).keySet();
            var missions = workbook.missions().stream()
                .map(mission -> new MissionInfo(assignId(ids, mission.missionId(), allowed), mission.title())).toList();
            return new WorkbookInfo(id, workbook.title(), missions);
        }).toList();
    }

    private <T> Map<UUID, T> byId(List<T> entries, Function<T, UUID> id) {
        return entries.stream().collect(Collectors.toMap(id, Function.identity()));
    }

    private UUID assignId(Set<UUID> ids, UUID id, Set<UUID> allowed) {
        UUID assigned = id == null ? UUID.randomUUID() : id;
        if ((id != null && !allowed.contains(id)) || !ids.add(assigned)) {
            throw new CurriculumDomainException(CurriculumErrorCode.CURRICULUM_SETTINGS_INVALID);
        }
        return assigned;
    }
}
