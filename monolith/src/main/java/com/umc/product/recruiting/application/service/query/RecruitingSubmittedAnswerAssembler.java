package com.umc.product.recruiting.application.service.query;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.umc.product.form.application.port.in.query.dto.AnswerInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSubmittedAnswersV2Info.SelectedOption;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSubmittedAnswersV2Info.SubmittedAnswer;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSubmittedAnswersV2Info.SubmittedFile;

/**
 * form 답을 내 지원서 화면의 답 모양으로 바꾼다. 조회는 하지 않는다.
 * 제출한 내용을 숨기지 않는다: 지워진 선택지는 스냅샷 내용으로, 지워진 파일은 지워진 파일로,
 * 지금 면접 칸 밖의 시각도 그대로 남긴다.
 */
@Component
public class RecruitingSubmittedAnswerAssembler {

    /**
     * 문항 ID → 답. 파일은 {@link RecruitingAnswerFileReader}가 읽은 것을 받는다.
     */
    public Map<Long, SubmittedAnswer> assemble(Collection<AnswerInfo> answers, Map<String, SubmittedFile> files) {
        return answers.stream().collect(Collectors.toMap(
            AnswerInfo::questionId,
            answer -> new SubmittedAnswer(
                answer.textValue(),
                selectedOptions(answer),
                files(answer, files),
                times(answer)
            )
        ));
    }

    private static List<SelectedOption> selectedOptions(AnswerInfo answer) {
        if (answer.selectedOptions() == null) {
            return List.of();
        }
        return answer.selectedOptions().stream()
            .map(option -> new SelectedOption(option.questionOptionId(), option.answeredAsContent()))
            .toList();
    }

    /**
     * form은 파일 ID를 순서 없는 집합으로 주므로 ID 순으로 고정한다.
     */
    private static List<SubmittedFile> files(AnswerInfo answer, Map<String, SubmittedFile> files) {
        if (answer.fileIds() == null) {
            return List.of();
        }
        return answer.fileIds().stream()
            .sorted()
            .map(fileId -> files.getOrDefault(fileId, SubmittedFile.deleted(fileId)))
            .toList();
    }

    private static List<Instant> times(AnswerInfo answer) {
        if (answer.times() == null) {
            return List.of();
        }
        return answer.times().stream().sorted(Comparator.naturalOrder()).toList();
    }
}
