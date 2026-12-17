package com.umc.product.recruiting.application.service.query;

import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.APPLICANT_MEMBER_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.organization.application.port.in.query.GetSchoolUseCase;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingMyApplicationV2Info;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationFixtures;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;

@ExtendWith(MockitoExtension.class)
@DisplayName("내 지원서 목록 조회")
class RecruitingMyApplicationV2QueryServiceTest {

    private static final Long SCHOOL_A = 10L;
    private static final Long REMOVED_SCHOOL = 20L;

    @Mock
    RecruitingMyApplicationReader applicationReader;
    @Mock
    GetSchoolUseCase getSchoolUseCase;

    @Test
    @DisplayName("학교는 한 번에 읽고 같은 학교 여러 줄은 합치며, 학교 행이 없는 지원서는 학교 이름·로고만 비운다")
    void readsSchoolsOnceAndKeepsApplicationOfMissingSchool() {
        // given
        RecruitingMyApplicationV2QueryService service = new RecruitingMyApplicationV2QueryService(
            applicationReader,
            new RecruitingApplicationSchoolReader(getSchoolUseCase),
            Clock.fixed(RecruitingApplicationFixtures.DURING_APPLICATION, ZoneOffset.UTC)
        );
        given(applicationReader.listShown(APPLICANT_MEMBER_ID)).willReturn(List.of(
            submitted(3L, SCHOOL_A),
            submitted(2L, REMOVED_SCHOOL),
            submitted(1L, SCHOOL_A)
        ));
        given(getSchoolUseCase.listDetailsByIds(Set.of(SCHOOL_A, REMOVED_SCHOOL)))
            .willReturn(List.of(
                school(SCHOOL_A, "UMC대학교", "https://storage/logo-a"),
                school(SCHOOL_A, "UMC대학교", "https://storage/logo-a")
            ));

        // when
        List<RecruitingMyApplicationV2Info> result = service.listMyApplications(APPLICANT_MEMBER_ID);

        // then
        then(getSchoolUseCase).should().listDetailsByIds(Set.of(SCHOOL_A, REMOVED_SCHOOL));
        assertThat(result).extracting(RecruitingMyApplicationV2Info::applicationId).containsExactly(3L, 2L, 1L);
        assertThat(result).extracting(info -> info.notice().schoolName())
            .containsExactly("UMC대학교", null, "UMC대학교");
        assertThat(result).extracting(info -> info.notice().schoolLogoImageUrl())
            .containsExactly("https://storage/logo-a", null, "https://storage/logo-a");
    }

    private static RecruitingApplication submitted(Long id, Long schoolId) {
        return RecruitingApplicationFixtures.application(
            id,
            RecruitingApplicationFixtures.publishedNotice(id, schoolId),
            RecruitingApplicationStatus.SUBMITTED
        );
    }

    private static SchoolDetailInfo school(Long schoolId, String name, String logoUrl) {
        return new SchoolDetailInfo(null, null, name, null, schoolId, null, logoUrl, List.of(), false, null, null);
    }
}
