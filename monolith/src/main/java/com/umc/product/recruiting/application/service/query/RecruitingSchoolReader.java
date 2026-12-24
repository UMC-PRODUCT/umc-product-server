package com.umc.product.recruiting.application.service.query;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.umc.product.organization.application.port.in.query.GetSchoolUseCase;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.domain.RecruitingApplication;

import lombok.RequiredArgsConstructor;

/**
 * 지원서·공고의 학교(회차 시즌의 학교)를 학교 마스터에서 한 번에 읽는다. 내 지원서와 비로그인 공고 목록이 같이 쓴다.
 * 회원의 지금 학교, 기수 참여, 지부 배정은 보지 않는다. 학교 행 자체가 없으면 결과에 그 학교(지원서)가 없다.
 */
@Component
@RequiredArgsConstructor
public class RecruitingSchoolReader {

    private final GetSchoolUseCase getSchoolUseCase;

    /**
     * 지원서 ID → 지원한 학교. 학교 조회는 지원서 수와 상관없이 한 번이다.
     */
    public Map<Long, SchoolDetailInfo> readByApplicationId(Collection<RecruitingApplication> applications) {
        Map<Long, SchoolDetailInfo> schoolById = readBySchoolId(applications.stream()
            .map(RecruitingSchoolReader::schoolIdOf)
            .collect(Collectors.toSet()));
        return applications.stream()
            .filter(application -> schoolById.containsKey(schoolIdOf(application)))
            .collect(Collectors.toMap(
                RecruitingApplication::getId,
                application -> schoolById.get(schoolIdOf(application))
            ));
    }

    /**
     * 학교 ID → 학교. 학교 조회는 학교 수와 상관없이 한 번이고, 학교 행이 없으면 결과에 그 학교가 없다.
     */
    public Map<Long, SchoolDetailInfo> readBySchoolId(Set<Long> schoolIds) {
        if (schoolIds.isEmpty()) {
            return Map.of();
        }
        // 학교가 활성 기수의 지부 여럿에 걸려 있으면 같은 학교가 여러 줄로 온다. 이름·로고는 같으므로 첫 줄을 쓴다.
        return getSchoolUseCase.listDetailsByIds(schoolIds).stream()
            .collect(Collectors.toMap(SchoolDetailInfo::schoolId, Function.identity(), (first, second) -> first));
    }

    private static Long schoolIdOf(RecruitingApplication application) {
        return application.getRound().getSeason().getSchoolId();
    }
}
