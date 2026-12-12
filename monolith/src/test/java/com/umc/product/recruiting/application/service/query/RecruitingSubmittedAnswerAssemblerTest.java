package com.umc.product.recruiting.application.service.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.umc.product.form.application.port.in.query.dto.AnswerInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSubmittedAnswersV2Info.SelectedOption;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSubmittedAnswersV2Info.SubmittedAnswer;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSubmittedAnswersV2Info.SubmittedFile;

@DisplayName("제출한 답 조립")
class RecruitingSubmittedAnswerAssemblerTest {

    private final RecruitingSubmittedAnswerAssembler assembler = new RecruitingSubmittedAnswerAssembler();

    @Test
    @DisplayName("지워진 선택지는 스냅샷 내용으로, 지워진 파일은 지워진 파일로, 면접 시각은 칸 밖 시각까지 오름차순으로 남긴다")
    void keepsSubmittedContentAsItWas() {
        // given
        Instant late = Instant.parse("2026-08-12T05:00:00Z");
        Instant early = Instant.parse("2026-08-11T00:00:00Z");
        Instant outsideCurrentSlots = Instant.parse("2026-08-01T00:00:00Z");
        SubmittedFile kept = new SubmittedFile("file-a", "포트폴리오.pdf", "https://storage/file-a", false);
        List<AnswerInfo> answers = List.of(
            AnswerInfo.builder().questionId(1L).textValue("김철수").build(),
            AnswerInfo.builder().questionId(2L).selectedOptions(List.of(
                new AnswerInfo.SelectedOption(31L, "1학년 재학중"),
                new AnswerInfo.SelectedOption(null, "지워진 선택지")
            )).build(),
            AnswerInfo.builder().questionId(3L).fileIds(Set.of("file-b", "file-a")).build(),
            AnswerInfo.builder().questionId(4L).times(Set.of(late, outsideCurrentSlots, early)).build()
        );

        // when
        Map<Long, SubmittedAnswer> result = assembler.assemble(answers, Map.of(
            "file-a", kept,
            "file-b", SubmittedFile.deleted("file-b")
        ));

        // then
        assertThat(result.get(1L).text()).isEqualTo("김철수");
        assertThat(result.get(1L).selectedOptions()).isEmpty();
        assertThat(result.get(2L).selectedOptions()).containsExactly(
            new SelectedOption(31L, "1학년 재학중"),
            new SelectedOption(null, "지워진 선택지")
        );
        assertThat(result.get(3L).files()).containsExactly(kept, new SubmittedFile("file-b", null, null, true));
        assertThat(result.get(4L).times()).containsExactly(outsideCurrentSlots, early, late);
    }
}
