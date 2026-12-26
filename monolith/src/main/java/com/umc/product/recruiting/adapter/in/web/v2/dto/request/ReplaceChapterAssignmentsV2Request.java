package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import java.util.List;

import org.hibernate.validator.constraints.CodePointLength;

import com.umc.product.organization.application.port.in.command.dto.ReplaceChapterAssignmentsCommand;
import com.umc.product.organization.application.port.in.command.dto.ReplaceChapterAssignmentsCommand.ChapterCommand;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public record ReplaceChapterAssignmentsV2Request(
    @NotBlank String revision,
    @NotNull List<@NotNull @Valid ChapterRequest> chapters,
    @NotNull List<@NotNull @Positive Long> deletedChapterIds
) {

    public ReplaceChapterAssignmentsCommand toCommand() {
        return new ReplaceChapterAssignmentsCommand(revision, chapters.stream().map(ChapterRequest::toCommand).toList(),
            deletedChapterIds);
    }

    public record ChapterRequest(@Positive Long chapterId, String temporaryKey,
                                 @NotBlank @CodePointLength(max = 255) @Pattern(regexp = "[^\\x00]*") String name,
                                 @NotNull List<@NotNull @Positive Long> schoolIds) {
        ChapterCommand toCommand() {
            return new ChapterCommand(chapterId, temporaryKey, name.strip(), schoolIds);
        }
    }
}
