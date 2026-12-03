package com.umc.product.recruiting.application.service.query;

import java.util.Comparator;
import java.util.Locale;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.organization.application.port.in.query.GetSchoolParticipationUseCase;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.application.port.in.query.RecruitingSchoolV2QueryUseCase;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecruitingSchoolV2QueryService implements RecruitingSchoolV2QueryUseCase {

    private final CheckChallengerAuthorityUseCase authority;
    private final GetSchoolParticipationUseCase schools;

    @Override
    public Page<SchoolDetailInfo> search(Long memberId, Long gisuId, String keyword, SchoolSort sort,
                                         int page, int size) {
        requireRead(memberId, gisuId);
        String term = keyword == null ? "" : keyword.strip().toLowerCase(Locale.ROOT);
        Comparator<SchoolDetailInfo> names = Comparator.comparing(SchoolDetailInfo::schoolName);
        if (sort == SchoolSort.NAME_DESC) {
            names = names.reversed();
        }
        var matching = schools.listByGisu(gisuId).stream()
            .filter(school -> school.schoolName().toLowerCase(Locale.ROOT).contains(term))
            .sorted(names.thenComparing(SchoolDetailInfo::schoolId))
            .toList();
        var pagination = PageRequest.of(page, size);
        return new PageImpl<>(matching.stream().skip(pagination.getOffset()).limit(size).toList(),
            pagination, matching.size());
    }

    @Override
    public SchoolDetailInfo getById(Long memberId, Long gisuId, Long schoolId) {
        requireRead(memberId, gisuId);
        return schools.getByGisuAndSchool(gisuId, schoolId);
    }

    private void requireRead(Long memberId, Long gisuId) {
        if (!authority.isCentralMemberInGisu(memberId, gisuId)) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
    }
}
