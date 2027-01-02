package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;
import java.util.List;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.domain.enums.QuestionType;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationFormSectionInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationFormV2Info;
import com.umc.product.recruiting.domain.enums.RecruitingFormSectionType;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 지원서 양식")
public record RecruitingApplicationFormV2Response(
    @Schema(description = "공고 ID(회차 ID)")
    Long noticeId,
    @Schema(description = "양식 섹션. 공통 섹션과 모든 파트의 섹션을 폼 순서대로 담습니다. "
        + "화면은 공통 섹션과 고른 희망 파트(firstChoice)의 섹션만 보여줍니다")
    List<Section> sections,
    @Schema(description = "고를 수 있는 면접 가능 시간 칸의 시작 시각(30분 칸). 면접이 없는 회차는 빈 배열")
    List<Instant> interviewSlots,
    @Schema(
        description = "응답을 만든 서버 시각(UTC, ms). 기기 시계와의 차이를 구해 서류 접수 종료 시각에 제출 버튼을 닫고, "
            + "제출 요청의 clientRequestedAt을 계산하는 데 씁니다",
        example = "2026-12-15T14:59:30.123Z"
    )
    Instant serverTime
) {
    public static RecruitingApplicationFormV2Response from(RecruitingApplicationFormV2Info info, Instant serverTime) {
        return new RecruitingApplicationFormV2Response(
            info.noticeId(),
            info.sections().stream().map(Section::from).toList(),
            info.interviewSlots(),
            serverTime
        );
    }

    @Schema(name = "RecruitingApplicationFormV2Section", description = "지원서 양식 섹션")
    public record Section(
        Long sectionId,
        @Schema(description = "COMMON(모든 지원자) 또는 TRACK(그 파트 지원자)")
        RecruitingFormSectionType type,
        @Schema(description = "TRACK 섹션의 파트. COMMON이면 null", nullable = true)
        ChallengerTrack track,
        String title,
        @Schema(nullable = true)
        String description,
        Long orderNo,
        List<Question> questions
    ) {
        static Section from(RecruitingApplicationFormSectionInfo info) {
            return new Section(
                info.sectionId(),
                info.type(),
                info.track(),
                info.title(),
                info.description(),
                info.orderNo(),
                info.questions().stream().map(Question::from).toList()
            );
        }
    }

    @Schema(name = "RecruitingApplicationFormV2Question", description = "지원서 양식 문항")
    public record Question(
        Long questionId,
        String title,
        @Schema(nullable = true)
        String description,
        @Schema(description = "문항 유형. `PORTFOLIO`는 링크나 PDF 파일 하나(200MB 이하)로 답합니다")
        QuestionType type,
        boolean required,
        Long orderNo,
        List<Option> options
    ) {
        static Question from(RecruitingApplicationFormSectionInfo.Question info) {
            return new Question(
                info.questionId(),
                info.title(),
                info.description(),
                info.type(),
                info.required(),
                info.orderNo(),
                info.options().stream().map(Option::from).toList()
            );
        }
    }

    @Schema(name = "RecruitingApplicationFormV2Option", description = "선택형 문항의 선택지")
    public record Option(
        Long optionId,
        String content,
        Long orderNo,
        boolean isOther
    ) {
        static Option from(RecruitingApplicationFormSectionInfo.Option info) {
            return new Option(info.optionId(), info.content(), info.orderNo(), info.isOther());
        }
    }
}
