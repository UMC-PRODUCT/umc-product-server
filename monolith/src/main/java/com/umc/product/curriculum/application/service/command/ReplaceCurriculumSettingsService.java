package com.umc.product.curriculum.application.service.command;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.command.ManageCurriculumUseCase;
import com.umc.product.curriculum.application.port.in.command.ManageOriginalWorkbookMissionUseCase;
import com.umc.product.curriculum.application.port.in.command.ManageOriginalWorkbookUseCase;
import com.umc.product.curriculum.application.port.in.command.ManageWeeklyCurriculumUseCase;
import com.umc.product.curriculum.application.port.in.command.ReplaceCurriculumSettingsUseCase;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.CreateCurriculumCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.CreateWeeklyCurriculumCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.EditCurriculumCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.EditWeeklyCurriculumCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand.CurriculumCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand.MissionCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand.WeekCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand.WorkbookCommand;
import com.umc.product.curriculum.application.port.in.command.dto.workbook.CreateOriginalWorkbookCommand;
import com.umc.product.curriculum.application.port.in.command.dto.workbook.EditOriginalWorkbookCommand;
import com.umc.product.curriculum.application.port.in.command.dto.workbook.EditOriginalWorkbookMissionCommand;
import com.umc.product.curriculum.application.port.in.command.dto.workbook.mission.CreateOriginalWorkbookMissionCommand;
import com.umc.product.curriculum.application.port.in.query.GetCurriculumSettingsUseCase;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.DetailInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.MissionInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.WeekInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.WorkbookInfo;
import com.umc.product.curriculum.application.port.out.CurriculumSettingsLockPort;
import com.umc.product.curriculum.application.port.out.LoadCurriculumPort;
import com.umc.product.curriculum.application.port.out.LoadOriginalWorkbookPort;
import com.umc.product.curriculum.application.port.out.LoadWeeklyCurriculumPort;
import com.umc.product.curriculum.application.port.out.SaveCurriculumPort;
import com.umc.product.curriculum.application.port.out.SaveWeeklyCurriculumPort;
import com.umc.product.curriculum.domain.Curriculum;
import com.umc.product.curriculum.domain.OriginalWorkbook;
import com.umc.product.curriculum.domain.WeeklyCurriculum;
import com.umc.product.curriculum.domain.enums.MissionType;
import com.umc.product.curriculum.domain.enums.OriginalWorkbookStatus;
import com.umc.product.curriculum.domain.enums.OriginalWorkbookType;
import com.umc.product.curriculum.domain.exception.CurriculumDomainException;
import com.umc.product.curriculum.domain.exception.CurriculumErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class ReplaceCurriculumSettingsService implements ReplaceCurriculumSettingsUseCase {

    private final CurriculumSettingsLockPort locks;
    private final LoadCurriculumPort loadCurriculums;
    private final SaveCurriculumPort saveCurriculums;
    private final GetCurriculumSettingsUseCase read;
    private final ManageCurriculumUseCase curriculums;
    private final ManageWeeklyCurriculumUseCase weeks;
    private final LoadWeeklyCurriculumPort loadWeeks;
    private final SaveWeeklyCurriculumPort saveWeeks;
    private final ManageOriginalWorkbookUseCase workbooks;
    private final LoadOriginalWorkbookPort loadWorkbooks;
    private final ManageOriginalWorkbookMissionUseCase missions;

    @Override
    public PartInfo replace(Long gisuId, ChallengerPart part, ReplaceCurriculumSettingsCommand command) {
        locks.lock(gisuId, part);
        PartInfo before = read.getPart(gisuId, part);
        if (!Objects.equals(before.revision(), command.revision())) {
            throw new CurriculumDomainException(CurriculumErrorCode.CURRICULUM_SETTINGS_STALE);
        }
        if (command.curriculums().size() > 1) {
            throw invalid();
        }
        DetailInfo existing = before.curriculums().isEmpty() ? null : before.curriculums().getFirst();
        if (command.curriculums().isEmpty()) {
            if (existing != null) {
                deleteCurriculum(existing);
            }
        } else {
            var draft = command.curriculums().getFirst();
            if (existing != null && draft.curriculumId() == null) {
                deleteCurriculum(existing);
                existing = null;
            }
            saveCurriculum(existing, draft, () -> curriculums.create(
                CreateCurriculumCommand.builder().gisuId(gisuId).part(part).title(draft.title()).build()));
        }
        return read.getPart(gisuId, part);
    }

    @Override
    public PartInfo replaceActivityPart(Long gisuId, Long partId, ReplaceCurriculumSettingsCommand command) {
        locks.lockActivityPart(gisuId, partId);
        PartInfo before = read.getActivityPart(gisuId, partId);
        if (!Objects.equals(before.revision(), command.revision())) {
            throw new CurriculumDomainException(CurriculumErrorCode.CURRICULUM_SETTINGS_STALE);
        }
        var byId = byId(before.curriculums(), DetailInfo::curriculumId);
        validateIds(byId, command.curriculums(), CurriculumCommand::curriculumId);

        var retainedIds = command.curriculums().stream().map(CurriculumCommand::curriculumId)
            .filter(Objects::nonNull).collect(Collectors.toSet());
        before.curriculums().stream().filter(item -> !retainedIds.contains(item.curriculumId()))
            .forEach(this::deleteCurriculum);
        var records = byId(loadCurriculums.listByActivityPart(gisuId, partId), Curriculum::getId);
        for (int index = 0; index < command.curriculums().size(); index++) {
            int order = index;
            var draft = command.curriculums().get(index);
            var existing = byId.get(draft.curriculumId());
            if (existing != null) {
                records.get(existing.curriculumId()).reorderInActivityPart(order);
            }
            saveCurriculum(existing, draft, () -> saveCurriculums
                .save(Curriculum.createForActivityPart(gisuId, partId, draft.title(), order)).getId());
        }
        return read.getActivityPart(gisuId, partId);
    }

    private void saveCurriculum(DetailInfo existing, CurriculumCommand draft, LongSupplier create) {
        if (!Objects.equals(draft.curriculumId(), existing == null ? null : existing.curriculumId())) {
            throw invalid();
        }
        validateWeekSlots(draft.weeks());
        Long id;
        if (existing == null) {
            id = create.getAsLong();
        } else {
            id = existing.curriculumId();
            if (!Objects.equals(existing.title(), draft.title())) {
                curriculums.edit(EditCurriculumCommand.builder().curriculumId(id).title(draft.title()).build());
            }
        }
        var weekById = byId(existing == null ? List.<WeekInfo>of() : existing.weeks(), WeekInfo::weekId);
        validateIds(weekById, draft.weeks(), WeekCommand::weekId);
        for (WeekInfo week : weekById.values()) {
            if (draft.weeks().stream().noneMatch(item -> Objects.equals(item.weekId(), week.weekId()))) {
                deleteWeek(week);
            }
        }
        stageWeekNumberChanges(id, weekById, draft.weeks());
        List<Long> savedIds = new ArrayList<>();
        for (WeekCommand week : draft.weeks()) {
            savedIds.add(saveWeek(id, weekById.get(week.weekId()), week));
        }
        if (!savedIds.isEmpty()) {
            var saved = byId(loadWeeks.findByCurriculumId(id, null), WeeklyCurriculum::getId);
            for (int order = 0; order < savedIds.size(); order++) {
                saved.get(savedIds.get(order)).reorderInSettings(order);
            }
        }
    }

    private void validateWeekSlots(List<WeekCommand> drafts) {
        var slots = new HashSet<WeekSlot>();
        for (WeekCommand draft : drafts) {
            if (!slots.add(new WeekSlot(draft.weekNo(), draft.extra()))) {
                throw new CurriculumDomainException(CurriculumErrorCode.WEEKLY_CURRICULUM_ALREADY_EXISTS);
            }
        }
    }

    private void stageWeekNumberChanges(Long curriculumId, Map<Long, WeekInfo> existing, List<WeekCommand> drafts) {
        var moves = drafts.stream().filter(draft -> {
            var previous = existing.get(draft.weekId());
            return previous != null && (!Objects.equals(previous.weekNo(), draft.weekNo())
                || previous.extra() != draft.extra());
        }).toList();
        if (moves.isEmpty()) {
            return;
        }

        // 기존 번호와 요청 번호를 피한 뒤 DB에 반영해 교환 중 유니크 제약에 걸리지 않게 합니다.
        var reserved = new HashSet<Long>();
        existing.values().forEach(week -> reserved.add(week.weekNo()));
        drafts.forEach(week -> reserved.add(week.weekNo()));
        var weeksById = byId(loadWeeks.findByCurriculumId(curriculumId, null), WeeklyCurriculum::getId);
        long temporary = 0;
        for (WeekCommand move : moves) {
            while (!reserved.add(temporary)) {
                temporary++;
            }
            weeksById.get(move.weekId()).updateWeekNo(temporary);
        }
        saveWeeks.flush();
    }

    private record WeekSlot(Long weekNo, boolean extra) {
    }

    private Long saveWeek(Long curriculumId, WeekInfo existing, WeekCommand draft) {
        Long weekId;
        if (existing == null) {
            weekId = weeks.create(CreateWeeklyCurriculumCommand.builder().curriculumId(curriculumId)
                .weekNo(draft.weekNo()).isExtra(draft.extra()).title(draft.title())
                .startsAt(draft.startAt()).endsAt(draft.endAt()).build());
        } else {
            weekId = existing.weekId();
            if (!Objects.equals(existing.weekNo(), draft.weekNo()) || existing.extra() != draft.extra()
                || !Objects.equals(existing.title(), draft.title())
                || !Objects.equals(existing.startAt(), draft.startAt())
                || !Objects.equals(existing.endAt(), draft.endAt())) {
                weeks.edit(EditWeeklyCurriculumCommand.builder().weeklyCurriculumId(weekId)
                    .weekNo(draft.weekNo()).isExtra(draft.extra()).title(draft.title())
                    .startsAt(Objects.equals(existing.startAt(), draft.startAt()) ? null : draft.startAt())
                    .endsAt(Objects.equals(existing.endAt(), draft.endAt()) ? null : draft.endAt()).build());
            }
        }
        var workbookById = byId(existing == null ? List.<WorkbookInfo>of() : existing.workbooks(),
            WorkbookInfo::workbookId);
        validateIds(workbookById, draft.workbooks(), WorkbookCommand::workbookId);
        for (WorkbookInfo workbook : workbookById.values()) {
            boolean retained = draft.workbooks().stream()
                .anyMatch(item -> Objects.equals(item.workbookId(), workbook.workbookId()));
            if (!retained) {
                deleteWorkbook(workbook);
            }
        }
        List<Long> savedIds = new ArrayList<>();
        for (WorkbookCommand workbook : draft.workbooks()) {
            WorkbookInfo previous = workbookById.get(workbook.workbookId());
            Long workbookId = saveWorkbook(weekId, previous, workbook);
            if (workbook.missions() != null) {
                saveMissions(workbookId, previous == null ? List.of() : previous.missions(), workbook.missions());
            }
            savedIds.add(workbookId);
        }
        if (!savedIds.isEmpty()) {
            var saved = byId(loadWorkbooks.batchGetByIds(savedIds), OriginalWorkbook::getId);
            for (int order = 0; order < savedIds.size(); order++) {
                saved.get(savedIds.get(order)).reorderInSettings(order);
            }
        }
        return weekId;
    }

    private Long saveWorkbook(Long weekId, WorkbookInfo previous, WorkbookCommand draft) {
        if (previous == null) {
            return workbooks.create(CreateOriginalWorkbookCommand.builder().weeklyCurriculumId(weekId)
                .title(draft.title()).description(draft.description()).url(draft.url())
                .content(draft.content()).type(Objects.requireNonNullElse(draft.type(), OriginalWorkbookType.MAIN))
                .initialStatus(OriginalWorkbookStatus.DRAFT).build());
        }
        if (draft.type() != null && previous.type() != draft.type()) {
            throw invalid();
        }
        workbooks.edit(EditOriginalWorkbookCommand.builder().originalWorkbookId(previous.workbookId())
            .title(draft.title()).description(draft.description()).url(draft.url()).content(draft.content()).build());
        return previous.workbookId();
    }

    private void saveMissions(Long workbookId, List<MissionInfo> previous, List<MissionCommand> drafts) {
        var missionById = byId(previous, MissionInfo::missionId);
        validateIds(missionById, drafts, MissionCommand::missionId);
        for (MissionInfo mission : previous) {
            if (drafts.stream().noneMatch(draft -> Objects.equals(draft.missionId(), mission.missionId()))) {
                missions.delete(mission.missionId());
            }
        }
        for (MissionCommand draft : drafts) {
            if (draft.missionId() == null) {
                missions.create(CreateOriginalWorkbookMissionCommand.builder().originalWorkbookId(workbookId)
                    .title(draft.title()).description(draft.description())
                    .missionType(Objects.requireNonNullElse(draft.missionType(), MissionType.PLAIN))
                    .isNecessary(Boolean.TRUE.equals(draft.necessary())).build());
            } else {
                missions.edit(EditOriginalWorkbookMissionCommand.builder().originalWorkbookMissionId(draft.missionId())
                    .title(draft.title()).description(draft.description()).missionType(draft.missionType())
                    .isNecessary(draft.necessary()).build());
            }
        }
    }

    private void deleteCurriculum(DetailInfo existing) {
        existing.weeks().forEach(this::deleteWeek);
        curriculums.delete(existing.curriculumId());
    }

    private void deleteWeek(WeekInfo week) {
        week.workbooks().forEach(this::deleteWorkbook);
        weeks.delete(week.weekId());
    }

    private void deleteWorkbook(WorkbookInfo workbook) {
        if (workbook.status() == OriginalWorkbookStatus.RELEASED) {
            throw new CurriculumDomainException(CurriculumErrorCode.WORKBOOK_DELETE_RESTRICTED);
        }
        for (MissionInfo mission : workbook.missions()) {
            missions.delete(mission.missionId());
        }
        workbooks.delete(workbook.workbookId());
    }

    private <T> Map<Long, T> byId(List<T> entries, Function<T, Long> id) {
        return entries.stream().collect(Collectors.toMap(id, Function.identity()));
    }

    private <T> void validateIds(Map<Long, ?> existing, List<T> drafts, Function<T, Long> id) {
        var seen = new HashSet<Long>();
        for (T draft : drafts) {
            Long value = id.apply(draft);
            if (value != null && (!existing.containsKey(value) || !seen.add(value))) {
                throw invalid();
            }
        }
    }

    private CurriculumDomainException invalid() {
        return new CurriculumDomainException(CurriculumErrorCode.CURRICULUM_SETTINGS_INVALID);
    }
}
