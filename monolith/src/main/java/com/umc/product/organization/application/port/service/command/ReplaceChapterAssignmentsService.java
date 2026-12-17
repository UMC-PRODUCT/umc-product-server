package com.umc.product.organization.application.port.service.command;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.command.EvictAuthoritySnapshotCacheUseCase;
import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.organization.application.port.in.command.ReplaceChapterAssignmentsUseCase;
import com.umc.product.organization.application.port.in.command.dto.ReplaceChapterAssignmentsCommand;
import com.umc.product.organization.application.port.in.command.dto.ReplaceChapterAssignmentsCommand.ChapterCommand;
import com.umc.product.organization.application.port.in.query.GetChapterAssignmentsUseCase;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterAssignmentsInfo;
import com.umc.product.organization.application.port.out.SchoolParticipationPort;
import com.umc.product.organization.application.port.out.command.SaveChapterPort;
import com.umc.product.organization.application.port.out.command.SaveChapterSchoolPort;
import com.umc.product.organization.application.port.out.query.LoadChapterPort;
import com.umc.product.organization.application.port.out.query.LoadGisuPort;
import com.umc.product.organization.application.port.out.query.LoadSchoolPort;
import com.umc.product.organization.domain.Chapter;
import com.umc.product.organization.domain.ChapterSchool;
import com.umc.product.organization.domain.School;
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class ReplaceChapterAssignmentsService implements ReplaceChapterAssignmentsUseCase {

    private final LoadGisuPort gisus;
    private final LoadChapterPort chapters;
    private final LoadSchoolPort schools;
    private final SaveChapterPort saveChapter;
    private final SaveChapterSchoolPort saveChapterSchool;
    private final SchoolParticipationPort participants;
    private final GetChapterAssignmentsUseCase getAssignments;
    private final GetMemberUseCase members;
    private final EvictAuthoritySnapshotCacheUseCase evict;

    @Override
    public ChapterAssignmentsInfo replace(Long gisuId, ReplaceChapterAssignmentsCommand command) {
        var gisu = gisus.getByIdForUpdate(gisuId);
        ChapterAssignmentsInfo before = getAssignments.getByGisuId(gisuId);
        if (!before.revision().equals(command.revision())) {
            throw new OrganizationDomainException(OrganizationErrorCode.CHAPTER_ASSIGNMENTS_CONFLICT);
        }
        Map<Long, Chapter> existing = chapters.findByGisuId(gisuId).stream()
            .collect(Collectors.toMap(Chapter::getId, Function.identity()));
        Set<Long> touchedSchools = participants.listSchoolIds(gisuId);
        validate(command, existing.keySet(), touchedSchools);
        var requestedIds = command.chapters().stream().flatMap(draft -> draft.schoolIds().stream()).toList();
        Map<Long, School> schoolById = schools.findAllByIds(requestedIds).stream()
            .collect(Collectors.toMap(School::getId, Function.identity()));

        saveChapterSchool.deleteAllByGisuId(gisuId);
        for (Long id : command.deletedChapterIds()) {
            saveChapter.delete(existing.get(id));
        }
        // 이름을 맞바꾸거나 삭제할 지부의 이름을 재사용할 수 있도록 기존 이름을 먼저 비웁니다.
        for (ChapterCommand draft : command.chapters()) {
            Chapter chapter = existing.get(draft.chapterId());
            if (chapter != null && !chapter.getName().equals(draft.name())) {
                chapter.rename(UUID.randomUUID().toString());
            }
        }
        saveChapter.flush();
        for (ChapterCommand draft : command.chapters()) {
            Chapter chapter = draft.chapterId() == null
                ? saveChapter.save(Chapter.create(gisu, draft.name()))
                : existing.get(draft.chapterId());
            chapter.rename(draft.name());
            for (Long schoolId : draft.schoolIds()) {
                saveChapterSchool.save(ChapterSchool.create(chapter, schoolById.get(schoolId)));
            }
        }
        saveChapter.flush();
        if (!touchedSchools.isEmpty()) {
            evict.evictByMemberIds(members.listIdsBySchoolIds(touchedSchools).values().stream()
                .flatMap(Set::stream).collect(Collectors.toSet()));
        }
        return getAssignments.getByGisuId(gisuId);
    }

    private void validate(ReplaceChapterAssignmentsCommand command, Set<Long> current, Set<Long> participants) {
        Set<Long> handled = new HashSet<>(command.deletedChapterIds());
        if (handled.size() != command.deletedChapterIds().size() || !current.containsAll(handled)) {
            throw invalid();
        }
        var keys = new HashSet<String>();
        var names = new HashSet<String>();
        var schools = new HashSet<Long>();
        for (ChapterCommand chapter : command.chapters()) {
            Long id = chapter.chapterId();
            String key = chapter.temporaryKey();
            if (id != null ? key != null || !current.contains(id) || !handled.add(id)
                : key == null || key.isBlank() || !keys.add(key)) {
                throw invalid();
            }
            if (!names.add(chapter.name())) {
                throw new OrganizationDomainException(OrganizationErrorCode.CHAPTER_NAME_DUPLICATED);
            }
            for (Long schoolId : chapter.schoolIds()) {
                if (!participants.contains(schoolId)) {
                    throw invalid();
                }
                if (!schools.add(schoolId)) {
                    throw new OrganizationDomainException(OrganizationErrorCode.SCHOOL_ALREADY_ASSIGNED_TO_CHAPTER);
                }
            }
        }
        if (!handled.equals(current)) {
            throw invalid();
        }
    }

    private OrganizationDomainException invalid() {
        return new OrganizationDomainException(OrganizationErrorCode.CHAPTER_ASSIGNMENTS_INVALID);
    }
}
