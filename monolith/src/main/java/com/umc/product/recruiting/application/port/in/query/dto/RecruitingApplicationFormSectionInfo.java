package com.umc.product.recruiting.application.port.in.query.dto;

import java.util.List;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.application.port.in.query.dto.FormWithStructureInfo;
import com.umc.product.form.domain.enums.QuestionType;
import com.umc.product.recruiting.domain.RecruitingFormSectionPolicy;
import com.umc.product.recruiting.domain.enums.RecruitingFormSectionType;

/**
 * 지원서 양식의 섹션 하나. 폼 섹션에 리크루팅 섹션 종류(COMMON·TRACK+파트)를 붙인 것이다.
 */
public record RecruitingApplicationFormSectionInfo(
    Long sectionId,
    RecruitingFormSectionType type,
    ChallengerTrack track,
    String title,
    String description,
    Long orderNo,
    List<Question> questions
) {

    public static RecruitingApplicationFormSectionInfo of(
        FormWithStructureInfo.SectionWithQuestions section,
        RecruitingFormSectionPolicy policy
    ) {
        return new RecruitingApplicationFormSectionInfo(
            section.sectionId(),
            policy.getType(),
            policy.getTrack(),
            section.title(),
            section.description(),
            section.orderNo(),
            section.questions().stream().map(Question::from).toList()
        );
    }

    public record Question(
        Long questionId,
        String title,
        String description,
        QuestionType type,
        boolean required,
        Long orderNo,
        List<Option> options
    ) {

        static Question from(FormWithStructureInfo.QuestionWithOptions question) {
            return new Question(
                question.questionId(),
                question.title(),
                question.description(),
                question.type(),
                question.isRequired(),
                question.orderNo(),
                question.options().stream().map(Option::from).toList()
            );
        }
    }

    public record Option(
        Long optionId,
        String content,
        Long orderNo,
        boolean isOther
    ) {

        static Option from(FormWithStructureInfo.Option option) {
            return new Option(option.optionId(), option.content(), option.orderNo(), option.isOther());
        }
    }
}
