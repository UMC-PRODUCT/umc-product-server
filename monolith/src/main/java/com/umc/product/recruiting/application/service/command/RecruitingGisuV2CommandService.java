package com.umc.product.recruiting.application.service.command;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.command.ManageGisuUseCase;
import com.umc.product.organization.application.port.in.command.dto.CreateGisuCommand;
import com.umc.product.organization.application.port.in.command.dto.ReviseGisuCommand;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;
import com.umc.product.recruiting.application.port.in.command.ManageRecruitingGisuV2UseCase;
import com.umc.product.recruiting.application.port.in.command.dto.EditRecruitingActivityPartCommand;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingActivityPartInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingGisuWithPartsInfo;
import com.umc.product.recruiting.application.port.out.LoadRecruitingSeasonPort;
import com.umc.product.recruiting.application.port.out.RecruitingActivityPartPort;
import com.umc.product.recruiting.application.port.out.RecruitingSettingsInitializerPort;
import com.umc.product.recruiting.application.service.RecruitingSettingsRoleSelection;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RecruitingGisuV2CommandService implements ManageRecruitingGisuV2UseCase {

    private final ManageGisuUseCase manageGisu;
    private final GetGisuUseCase getGisu;
    private final LoadRecruitingSeasonPort seasons;
    private final RecruitingSettingsInitializerPort initializers;
    private final RecruitingSettingsRoleSelection roleSelection;
    private final RecruitingActivityPartPort activityParts;
    private final Clock clock;

    @Override
    public RecruitingGisuWithPartsInfo create(Long memberId, Long challengerRoleId, CreateGisuCommand command, List<String> partNames) {
        var role = roleSelection.selectForGlobalSettings(memberId, challengerRoleId);
        RecruitingSettingsRoleSelection.require(role.centralCore());
        List<String> names = partNames.stream().map(String::strip).toList();
        if (names.stream().anyMatch(this::invalidPartName) || new HashSet<>(names).size() != names.size()) {
            throw new RecruitingDomainException(RecruitingErrorCode.ACTIVITY_PART_NAMES_INVALID);
        }
        Long gisuId = manageGisu.createForSettings(command);
        activityParts.saveAll(gisuId, names);
        if (challengerRoleId != null) {
            initializers.save(gisuId, memberId);
        }
        return RecruitingGisuWithPartsInfo.of(getGisu.getById(gisuId), activityParts.listByGisuId(gisuId));
    }

    @Override
    public GisuInfo update(Long memberId, Long gisuId, Long challengerRoleId, ReviseGisuCommand command,
                           List<EditRecruitingActivityPartCommand> partChanges, List<Long> deletePartIds) {
        requireManager(memberId, gisuId, challengerRoleId);
        boolean revisingGisuInfo = (partChanges.isEmpty() && deletePartIds.isEmpty()) || command.generation() != null
            || command.startAt() != null || command.endAt() != null
            || command.recruitingStartAt() != null || command.recruitingEndAt() != null;
        manageGisu.lockForSettingsUpdate(gisuId, revisingGisuInfo);
        requireManager(memberId, gisuId, challengerRoleId);
        GisuInfo before = getGisu.getById(gisuId);
        if (before.settingsClosed(clock.instant())) {
            throw new OrganizationDomainException(OrganizationErrorCode.GISU_SETTINGS_CLOSED);
        }
        if (!deletePartIds.isEmpty() && !before.canDeleteActivityParts(clock.instant())) {
            throw new RecruitingDomainException(RecruitingErrorCode.ACTIVITY_PART_DELETE_CLOSED);
        }
        if (revisingGisuInfo) {
            manageGisu.update(gisuId, command);
        }
        GisuInfo updated = revisingGisuInfo ? getGisu.getById(gisuId) : before;
        if (!partChanges.isEmpty() || !deletePartIds.isEmpty()) {
            editParts(updated, partChanges, deletePartIds);
        }
        return updated;
    }

    private void editParts(GisuInfo gisu, List<EditRecruitingActivityPartCommand> partChanges,
                           List<Long> deletePartIds) {
        Long gisuId = gisu.gisuId();
        var current = activityParts.listByGisuIdForUpdate(gisuId).stream()
            .collect(Collectors.toMap(RecruitingActivityPartInfo::partId, RecruitingActivityPartInfo::name));
        var deleted = new HashSet<>(deletePartIds);
        if (!deleted.isEmpty()) {
            if (!gisu.canDeleteActivityParts(clock.instant())) {
                throw new RecruitingDomainException(RecruitingErrorCode.ACTIVITY_PART_DELETE_CLOSED);
            }
            if (!current.keySet().containsAll(deleted)) {
                throw new RecruitingDomainException(RecruitingErrorCode.ACTIVITY_PART_NOT_FOUND);
            }
            if (deleted.size() != deletePartIds.size() || partChanges.stream().anyMatch(p -> deleted.contains(p.partId()))) {
                throw new RecruitingDomainException(RecruitingErrorCode.ACTIVITY_PART_DELETE_INVALID);
            }
            current.keySet().removeAll(deleted);
        }
        List<String> additions = new ArrayList<>();
        Map<Long, String> requested = new LinkedHashMap<>();
        for (var part : partChanges) {
            String name = part.name().strip();
            if (part.partId() == null) {
                additions.add(name);
                continue;
            }
            if (!current.containsKey(part.partId())) {
                throw new RecruitingDomainException(RecruitingErrorCode.ACTIVITY_PART_NOT_FOUND);
            }
            if (requested.putIfAbsent(part.partId(), name) != null) {
                throw new RecruitingDomainException(RecruitingErrorCode.ACTIVITY_PART_NAMES_INVALID,
                    "같은 활동 파트는 한 번만 수정할 수 있어요.");
            }
        }

        List<String> finalNames = current.entrySet().stream()
            .map(part -> requested.getOrDefault(part.getKey(), part.getValue())).collect(Collectors.toCollection(ArrayList::new));
        finalNames.addAll(additions);
        if (finalNames.stream().anyMatch(this::invalidPartName) || new HashSet<>(finalNames).size() != finalNames.size()) {
            throw new RecruitingDomainException(RecruitingErrorCode.ACTIVITY_PART_NAMES_INVALID);
        }

        requested.entrySet().removeIf(part -> part.getValue().equals(current.get(part.getKey())));
        if (!deleted.isEmpty()) {
            activityParts.deleteByGisuIdAndIds(gisuId, deletePartIds);
        }
        activityParts.renameAll(gisuId, requested);
        if (!additions.isEmpty()) {
            activityParts.saveAll(gisuId, additions);
        }
    }

    private boolean invalidPartName(String name) {
        return name.isBlank() || name.indexOf(0) >= 0;
    }

    @Override
    public void delete(Long memberId, Long gisuId, Long challengerRoleId) {
        requireManager(memberId, gisuId, challengerRoleId);
        manageGisu.lockForSettingsUpdate(gisuId, false);
        requireManager(memberId, gisuId, challengerRoleId);
        GisuInfo gisu = getGisu.getById(gisuId);
        if (gisu.deletionClosed(clock.instant())) {
            if (gisu.recruitingStartAt() != null) {
                throw new OrganizationDomainException(OrganizationErrorCode.RECRUITING_STARTED_DELETE_FORBIDDEN);
            }
            throw new OrganizationDomainException(OrganizationErrorCode.ENDED_GISU_DELETE_FORBIDDEN);
        }
        if (!seasons.listByGisuId(gisuId).isEmpty()) {
            throw new OrganizationDomainException(OrganizationErrorCode.GISU_HAS_ASSOCIATED_CHAPTERS,
                "연결된 모집 시즌이 있어 기수를 삭제할 수 없어요.");
        }
        manageGisu.deleteGisuForSettings(gisuId);
    }

    private void requireManager(Long memberId, Long gisuId, Long challengerRoleId) {
        var role = roleSelection.requireInGisu(memberId, gisuId, challengerRoleId);
        RecruitingSettingsRoleSelection.require(role.centralCore());
    }
}
