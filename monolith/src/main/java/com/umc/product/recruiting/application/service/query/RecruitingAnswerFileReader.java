package com.umc.product.recruiting.application.service.query;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.umc.product.form.application.port.in.query.dto.AnswerInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSubmittedAnswersV2Info.SubmittedFile;
import com.umc.product.storage.application.port.in.query.GetFileUseCase;
import com.umc.product.storage.application.port.in.query.dto.FileInfo;

import lombok.RequiredArgsConstructor;

/**
 * 제출한 답들의 첨부 파일을 한 번에 읽는다. storage에 없는 파일(제출 뒤 지원자가 지움)은 지워진 파일로 표시한다.
 * 열람 주소 서명이 실패하면 storage 오류가 그대로 전파된다.
 */
@Component
@RequiredArgsConstructor
public class RecruitingAnswerFileReader {

    private final GetFileUseCase getFileUseCase;

    /**
     * 파일 ID → 첨부 파일. 파일 조회는 답·파일 수와 상관없이 한 번이다.
     */
    public Map<String, SubmittedFile> read(Collection<AnswerInfo> answers) {
        List<String> fileIds = answers.stream()
            .map(AnswerInfo::fileIds)
            .filter(Objects::nonNull)
            .flatMap(Collection::stream)
            .distinct()
            .toList();
        if (fileIds.isEmpty()) {
            return Map.of();
        }
        Map<String, FileInfo> found = getFileUseCase.findAllByIds(fileIds);
        return fileIds.stream()
            .collect(Collectors.toMap(Function.identity(), fileId -> toSubmittedFile(fileId, found)));
    }

    private static SubmittedFile toSubmittedFile(String fileId, Map<String, FileInfo> found) {
        FileInfo file = found.get(fileId);
        if (file == null) {
            return SubmittedFile.deleted(fileId);
        }
        return new SubmittedFile(fileId, file.originalFileName(), file.fileLink(), false);
    }
}
