package com.umc.product.curriculum.application.service.command;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.command.ManageCurriculumUseCase;
import com.umc.product.curriculum.application.port.in.command.ManageOriginalWorkbookUseCase;
import com.umc.product.curriculum.application.port.in.command.ManageWeeklyCurriculumUseCase;
import com.umc.product.curriculum.application.port.in.command.ReplaceCurriculumSettingsUseCase;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.CreateCurriculumCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.CreateWeeklyCurriculumCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.EditCurriculumCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.EditWeeklyCurriculumCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand.CurriculumCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand.WeekCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand.WorkbookCommand;
import com.umc.product.curriculum.application.port.in.command.dto.workbook.CreateOriginalWorkbookCommand;
import com.umc.product.curriculum.application.port.in.command.dto.workbook.EditOriginalWorkbookCommand;
import com.umc.product.curriculum.application.port.in.query.GetCurriculumSettingsUseCase;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.DetailInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.WeekInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.WorkbookInfo;
import com.umc.product.curriculum.application.port.out.CurriculumSettingsLockPort;
import com.umc.product.curriculum.application.port.out.LoadOriginalWorkbookMissionPort;
import com.umc.product.curriculum.domain.enums.OriginalWorkbookStatus;
import com.umc.product.curriculum.domain.exception.CurriculumDomainException;
import com.umc.product.curriculum.domain.exception.CurriculumErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class ReplaceCurriculumSettingsService implements ReplaceCurriculumSettingsUseCase {

    private final CurriculumSettingsLockPort locks;
    private final GetCurriculumSettingsUseCase read;
    private final ManageCurriculumUseCase curriculums;
    private final ManageWeeklyCurriculumUseCase weeks;
    private final ManageOriginalWorkbookUseCase workbooks;
    private final LoadOriginalWorkbookMissionPort missions;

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
            saveCurriculum(gisuId, part, existing, draft);
        }
        return read.getPart(gisuId, part);
    }

    private void saveCurriculum(Long gisuId, ChallengerPart part, DetailInfo existing, CurriculumCommand draft) {
        if (!Objects.equals(draft.curriculumId(), existing == null ? null : existing.curriculumId())) {
            throw invalid();
        }
        Long id;
        if (existing == null) {
            id = curriculums.create(CreateCurriculumCommand.builder().gisuId(gisuId).part(part)
                .title(draft.title()).build());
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
        for (WeekCommand week : draft.weeks()) {
            saveWeek(id, week.weekId() == null ? null : weekById.get(week.weekId()), week);
        }
    }

    private void saveWeek(Long curriculumId, WeekInfo existing, WeekCommand draft) {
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
        for (WorkbookCommand workbook : draft.workbooks()) {
            if (workbook.workbookId() == null) {
                workbooks.create(CreateOriginalWorkbookCommand.builder().weeklyCurriculumId(weekId)
                    .title(workbook.title()).description(workbook.description()).url(workbook.url())
                    .content(workbook.content()).type(workbook.type())
                    .initialStatus(OriginalWorkbookStatus.DRAFT).build());
            } else {
                if (workbookById.get(workbook.workbookId()).type() != workbook.type()) {
                    throw invalid();
                }
                workbooks.edit(EditOriginalWorkbookCommand.builder().originalWorkbookId(workbook.workbookId())
                    .title(workbook.title()).description(workbook.description()).url(workbook.url())
                    .content(workbook.content()).build());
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
        if (workbook.status() == OriginalWorkbookStatus.RELEASED
            || !missions.findByOriginalWorkbookIdIn(List.of(workbook.workbookId())).isEmpty()) {
            throw new CurriculumDomainException(CurriculumErrorCode.WORKBOOK_DELETE_RESTRICTED);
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
