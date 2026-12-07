package com.umc.product.recruiting.application.service.query;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.application.port.in.query.ListMyRecruitingApplicationsV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingMyApplicationV2Info;
import com.umc.product.recruiting.domain.RecruitingApplication;

import lombok.RequiredArgsConstructor;

/**
 * 내 지원서 목록. 공고가 지금 탭에 보이는지, 회원의 지금 학교는 보지 않는다.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingMyApplicationV2QueryService
    implements ListMyRecruitingApplicationsV2UseCase {

    private final RecruitingMyApplicationReader applicationReader;
    private final RecruitingApplicationSchoolReader schoolReader;
    private final Clock clock;

    @Override
    public List<RecruitingMyApplicationV2Info> listMyApplications(Long memberId) {
        Instant now = Instant.now(clock);
        List<RecruitingApplication> applications = applicationReader.listShown(memberId);
        Map<Long, SchoolDetailInfo> schools = schoolReader.readByApplicationId(applications);
        return applications.stream()
            .map(application -> RecruitingMyApplicationV2Info.of(application, schools.get(application.getId()), now))
            .toList();
    }
}
