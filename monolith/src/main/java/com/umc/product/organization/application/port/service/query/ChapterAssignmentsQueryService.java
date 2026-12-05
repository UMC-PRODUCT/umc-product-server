package com.umc.product.organization.application.port.service.query;

import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;

import com.umc.product.organization.application.port.in.query.GetChapterAssignmentsUseCase;
import com.umc.product.organization.application.port.in.query.GetChapterUseCase;
import com.umc.product.organization.application.port.in.query.GetSchoolParticipationUseCase;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterAssignmentsInfo;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterWithSchoolsInfo;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterWithSchoolsInfo.SchoolInfo;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChapterAssignmentsQueryService implements GetChapterAssignmentsUseCase {

    private final GetChapterUseCase chapters;
    private final GetSchoolParticipationUseCase participants;

    @Override
    public ChapterAssignmentsInfo getByGisuId(Long gisuId) {
        var schoolById = participants.listByGisu(gisuId).stream()
            .collect(Collectors.toMap(SchoolDetailInfo::schoolId, Function.identity()));
        List<ChapterWithSchoolsInfo> assigned = chapters.getChaptersWithSchoolsByGisuId(gisuId).stream()
            .sorted(Comparator.comparing(ChapterWithSchoolsInfo::chapterId))
            .map(chapter -> new ChapterWithSchoolsInfo(chapter.chapterId(), chapter.chapterName(),
                chapter.schools().stream().map(school -> {
                    var detail = schoolById.get(school.schoolId());
                    return detail == null ? school : new SchoolInfo(detail.schoolId(), detail.schoolName());
                }).sorted(Comparator.comparing(SchoolInfo::schoolId)).toList()))
            .toList();
        var assignedIds = assigned.stream().flatMap(chapter -> chapter.schools().stream())
            .map(SchoolInfo::schoolId).collect(Collectors.toSet());
        var unassigned = schoolById.values().stream()
            .filter(school -> !assignedIds.contains(school.schoolId()))
            .map(school -> new SchoolInfo(school.schoolId(), school.schoolName()))
            .sorted(Comparator.comparing(SchoolInfo::schoolId))
            .toList();
        String revision = DigestUtils.md5DigestAsHex((gisuId + ":" + assigned + ":" + unassigned)
            .getBytes(StandardCharsets.UTF_8));
        return new ChapterAssignmentsInfo(revision, assigned, unassigned);
    }
}
