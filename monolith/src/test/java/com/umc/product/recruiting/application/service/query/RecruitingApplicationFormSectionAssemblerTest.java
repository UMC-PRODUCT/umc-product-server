package com.umc.product.recruiting.application.service.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.application.port.in.query.dto.FormWithStructureInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationFormSectionInfo;
import com.umc.product.recruiting.application.port.out.LoadRecruitingFormSectionPolicyPort;
import com.umc.product.recruiting.domain.RecruitingApplicationFixtures;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingFormSectionPolicy;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingRoundConfiguration;
import com.umc.product.recruiting.domain.RecruitingSeason;

@ExtendWith(MockitoExtension.class)
@DisplayName("지원서 열람용 섹션 조립")
class RecruitingApplicationFormSectionAssemblerTest {

    private static final Long APPLICATION_FORM_ID = 50L;
    private static final Long COMMON = 11L;
    private static final Long PLAN = 12L;
    private static final Long DESIGN = 13L;
    private static final Long WEB = 14L;

    @Mock
    LoadRecruitingFormSectionPolicyPort loadSectionPolicyPort;

    @InjectMocks
    RecruitingApplicationFormSectionAssembler assembler;

    @Test
    @DisplayName("공통 섹션과 지원한 파트(1·2지망)의 섹션만 폼 순서대로 남긴다")
    void keepsCommonAndAppliedTrackSections() {
        // given
        RecruitingApplicationForm notice = noticeRecruiting(
            ChallengerTrack.PLAN, ChallengerTrack.DESIGN, ChallengerTrack.WEB_PRODUCT_ENGINEER);
        given(loadSectionPolicyPort.listByApplicationFormId(APPLICATION_FORM_ID)).willReturn(List.of(
            RecruitingFormSectionPolicy.createCommon(notice, COMMON),
            RecruitingFormSectionPolicy.createTrack(notice, PLAN, ChallengerTrack.PLAN),
            RecruitingFormSectionPolicy.createTrack(notice, DESIGN, ChallengerTrack.DESIGN),
            RecruitingFormSectionPolicy.createTrack(notice, WEB, ChallengerTrack.WEB_PRODUCT_ENGINEER)
        ));
        FormWithStructureInfo structure = structure(COMMON, PLAN, DESIGN, WEB);

        // when
        List<RecruitingApplicationFormSectionInfo> firstOnly =
            assembler.assembleFor(APPLICATION_FORM_ID, structure, ChallengerTrack.PLAN, null);
        List<RecruitingApplicationFormSectionInfo> withSecond =
            assembler.assembleFor(APPLICATION_FORM_ID, structure, ChallengerTrack.PLAN, ChallengerTrack.DESIGN);

        // then
        assertThat(firstOnly).extracting(RecruitingApplicationFormSectionInfo::sectionId).containsExactly(COMMON, PLAN);
        assertThat(withSecond).extracting(RecruitingApplicationFormSectionInfo::sectionId)
            .containsExactly(COMMON, PLAN, DESIGN);
    }

    private static RecruitingApplicationForm noticeRecruiting(ChallengerTrack... tracks) {
        RecruitingRound round = RecruitingRound.createRegular(
            RecruitingSeason.create(RecruitingApplicationFixtures.GISU_ID, 10L),
            RecruitingRoundConfiguration.of(
                List.of(tracks),
                false,
                RecruitingApplicationFixtures.DOCUMENT_START,
                RecruitingApplicationFixtures.DOCUMENT_END,
                RecruitingApplicationFixtures.DOCUMENT_RESULT,
                false,
                null,
                null,
                RecruitingApplicationFixtures.FINAL_RESULT,
                null,
                null,
                null
            )
        );
        return RecruitingApplicationForm.create(round, 100L);
    }

    private static FormWithStructureInfo structure(Long... sectionIds) {
        return FormWithStructureInfo.builder()
            .sections(Arrays.stream(sectionIds)
                .map(sectionId -> FormWithStructureInfo.SectionWithQuestions.builder()
                    .sectionId(sectionId)
                    .title("섹션 " + sectionId)
                    .orderNo(sectionId)
                    .questions(List.of())
                    .build())
                .toList())
            .build();
    }
}
