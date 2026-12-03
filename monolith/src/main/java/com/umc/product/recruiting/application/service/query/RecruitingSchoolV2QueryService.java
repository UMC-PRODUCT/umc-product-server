package com.umc.product.recruiting.application.service.query;

import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.challenger.application.port.in.query.GetChallengerUseCase;
import com.umc.product.challenger.application.port.in.query.dto.ChallengerBasicInfo;
import com.umc.product.common.domain.enums.ChallengerStatus;
import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.organization.application.port.in.query.GetSchoolParticipationUseCase;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.application.port.in.query.RecruitingSchoolV2QueryUseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSchoolV2Info;
import com.umc.product.recruiting.application.service.RecruitingSettingsSchoolAccess;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecruitingSchoolV2QueryService implements RecruitingSchoolV2QueryUseCase {

    private final RecruitingSettingsSchoolAccess access;
    private final GetSchoolParticipationUseCase schools;
    private final GetChallengerUseCase challengers;
    private final GetMemberUseCase members;

    @Override
    public Page<RecruitingSchoolV2Info> search(Long memberId, Long gisuId, Long chapterId, String keyword,
                                               SchoolSort sort, int page, int size) {
        var scope = access.inGisu(memberId, gisuId);
        RecruitingSettingsSchoolAccess.require(scope.isStaff());
        String term = keyword == null ? "" : keyword.strip().toLowerCase(Locale.ROOT);
        var matching = schools.listByGisu(gisuId).stream()
            .filter(school -> chapterId == null || Objects.equals(chapterId, school.chapterId()))
            .filter(school -> matches(school.schoolName(), term) || matches(school.shortName(), term))
            .toList();
        var pagination = PageRequest.of(page, size);
        if (matching.isEmpty()) {
            return Page.empty(pagination);
        }

        var counts = countMembers(gisuId);
        return new PageImpl<>(matching.stream().map(school -> toInfo(school, scope, counts))
            .sorted(comparator(sort)).skip(pagination.getOffset()).limit(size).toList(), pagination, matching.size());
    }

    @Override
    public RecruitingSchoolV2Info getById(Long memberId, Long gisuId, Long schoolId) {
        var scope = access.inGisu(memberId, gisuId);
        RecruitingSettingsSchoolAccess.require(scope.isStaff());
        return toInfo(schools.getByGisuAndSchool(gisuId, schoolId), scope, countMembers(gisuId));
    }

    private Map<Long, Long> countMembers(Long gisuId) {
        var memberIds = challengers.listBasicByGisuId(gisuId).stream()
            .filter(challenger -> challenger.challengerStatus() == ChallengerStatus.ACTIVE
                || challenger.challengerStatus() == ChallengerStatus.GRADUATED)
            .map(ChallengerBasicInfo::memberId)
            .collect(Collectors.toSet());
        return members.findAllSchoolIdsByIds(memberIds).values().stream().filter(Objects::nonNull)
            .collect(Collectors.groupingBy(schoolId -> schoolId, Collectors.counting()));
    }

    private RecruitingSchoolV2Info toInfo(SchoolDetailInfo school, RecruitingSettingsSchoolAccess.Scope scope,
                                          Map<Long, Long> counts) {
        return new RecruitingSchoolV2Info(school, counts.getOrDefault(school.schoolId(), 0L),
            scope.canEditSchool(school.schoolId(), school.chapterId()));
    }

    private boolean matches(String name, String term) {
        return name != null && name.toLowerCase(Locale.ROOT).contains(term);
    }

    private Comparator<RecruitingSchoolV2Info> comparator(SchoolSort sort) {
        Comparator<RecruitingSchoolV2Info> name = Comparator.comparing(info -> info.school().schoolName());
        var selected = switch (sort) {
            case NAME_ASC -> name;
            case NAME_DESC -> name.reversed();
            case CHAPTER_ASC -> Comparator.comparing((RecruitingSchoolV2Info info) -> info.school().chapterName(),
                Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(name);
            case CHAPTER_DESC -> Comparator.comparing((RecruitingSchoolV2Info info) -> info.school().chapterName(),
                Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(name);
            case MEMBER_COUNT_ASC -> Comparator.comparingLong(RecruitingSchoolV2Info::memberCount).thenComparing(name);
            case MEMBER_COUNT_DESC -> Comparator.comparingLong(RecruitingSchoolV2Info::memberCount).reversed()
                .thenComparing(name);
        };
        return selected.thenComparing(info -> info.school().schoolId());
    }
}
