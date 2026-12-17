package com.umc.product.recruiting.application.service.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.form.application.port.in.query.dto.AnswerInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSubmittedAnswersV2Info.SubmittedFile;
import com.umc.product.storage.application.port.in.query.GetFileUseCase;
import com.umc.product.storage.application.port.in.query.dto.FileInfo;
import com.umc.product.storage.domain.enums.FileCategory;

@ExtendWith(MockitoExtension.class)
@DisplayName("제출한 답의 첨부 파일 조회")
class RecruitingAnswerFileReaderTest {

    @Mock
    GetFileUseCase getFileUseCase;

    @InjectMocks
    RecruitingAnswerFileReader fileReader;

    @Test
    @DisplayName("여러 답의 파일 ID를 모아 한 번에 조회하고, storage에 없는 파일은 지워진 파일로 표시한다")
    void readsAllFilesOnceAndMarksMissingAsDeleted() {
        // given
        List<AnswerInfo> answers = List.of(
            AnswerInfo.builder().questionId(1L).fileIds(Set.of("file-a", "file-gone")).build(),
            AnswerInfo.builder().questionId(2L).fileIds(Set.of("file-a")).build(),
            AnswerInfo.builder().questionId(3L).textValue("파일 없는 답").build()
        );
        given(getFileUseCase.findAllByIds(anyList())).willReturn(Map.of("file-a", file("file-a")));

        // when
        Map<String, SubmittedFile> result = fileReader.read(answers);

        // then
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> requested = ArgumentCaptor.forClass(List.class);
        then(getFileUseCase).should().findAllByIds(requested.capture());
        assertThat(requested.getValue()).containsExactlyInAnyOrder("file-a", "file-gone");
        assertThat(result).containsOnly(
            Map.entry("file-a", new SubmittedFile("file-a", "포트폴리오.pdf", "https://storage/file-a", false)),
            Map.entry("file-gone", new SubmittedFile("file-gone", null, null, true))
        );
    }

    private static FileInfo file(String fileId) {
        return new FileInfo(fileId, "포트폴리오.pdf", FileCategory.PORTFOLIO, "application/pdf", 100L,
            "https://storage/" + fileId, true, 7L, Instant.parse("2026-08-01T00:00:00Z"));
    }
}
