package com.umc.product.recruiting.application.service.query;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.application.port.in.query.dto.FormWithStructureInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationFormSectionInfo;
import com.umc.product.recruiting.application.port.out.LoadRecruitingFormSectionPolicyPort;
import com.umc.product.recruiting.domain.RecruitingFormSectionPolicy;

import lombok.RequiredArgsConstructor;

/**
 * 폼 구조에 리크루팅 섹션 종류(COMMON·TRACK+파트)를 붙인다. 섹션 정책이 없는 섹션은 지원자가 답할 수 없으므로 뺀다.
 * 폼이 준 섹션·문항 순서를 그대로 둔다. 지원서 양식 조회와 지원서 열람이 같은 모양으로 쓴다.
 */
@Component
@RequiredArgsConstructor
public class RecruitingApplicationFormSectionAssembler {

    private final LoadRecruitingFormSectionPolicyPort loadSectionPolicyPort;

    public List<RecruitingApplicationFormSectionInfo> assemble(
        Long applicationFormId,
        FormWithStructureInfo structure
    ) {
        return assemble(structure, loadSectionPolicyPort.listByApplicationFormId(applicationFormId));
    }

    /**
     * 지원서 열람용. 공통 섹션과 지원한 파트(1·2지망)의 섹션만 남긴다. 판정은 {@link RecruitingFormSectionPolicy#appliesTo}다.
     */
    public List<RecruitingApplicationFormSectionInfo> assembleFor(
        Long applicationFormId,
        FormWithStructureInfo structure,
        ChallengerTrack firstChoice,
        ChallengerTrack secondChoice
    ) {
        return assemble(structure, loadSectionPolicyPort.listByApplicationFormId(applicationFormId).stream()
            .filter(policy -> policy.appliesTo(firstChoice, secondChoice))
            .toList());
    }

    private static List<RecruitingApplicationFormSectionInfo> assemble(
        FormWithStructureInfo structure,
        List<RecruitingFormSectionPolicy> policies
    ) {
        Map<Long, RecruitingFormSectionPolicy> policyBySectionId = policies.stream()
            .collect(Collectors.toMap(RecruitingFormSectionPolicy::getFormSectionId, Function.identity()));
        return structure.sections().stream()
            .filter(section -> policyBySectionId.containsKey(section.sectionId()))
            .map(section -> RecruitingApplicationFormSectionInfo.of(
                section,
                policyBySectionId.get(section.sectionId())
            ))
            .toList();
    }
}
