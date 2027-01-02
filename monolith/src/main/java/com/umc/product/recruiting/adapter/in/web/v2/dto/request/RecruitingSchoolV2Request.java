package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import java.util.List;
import java.util.UUID;

import org.hibernate.validator.constraints.CodePointLength;

import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand;
import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand.SchoolLinkCommand;
import com.umc.product.organization.application.port.in.command.dto.UpdateSchoolCommand;
import com.umc.product.organization.domain.enums.SchoolLinkType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public final class RecruitingSchoolV2Request {

    public static final String REVISION_PATTERN = "(?i)[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}";

    public static UUID parseRevision(String revision) {
        return revision == null ? null : UUID.fromString(revision);
    }

    private static final String WITHOUT_NUL = "[^\\x00]*";

    private static String normalizeSchoolName(String name) {
        if (name == null) {
            return null;
        }
        int start = 0;
        int end = name.length();
        while (start < end && isSpace(name.charAt(start))) {
            start++;
        }
        while (end > start && isSpace(name.charAt(end - 1))) {
            end--;
        }
        return name.substring(start, end);
    }

    private static boolean isSpace(char value) {
        return Character.isWhitespace(value) || Character.isSpaceChar(value);
    }

    private RecruitingSchoolV2Request() {
    }

    public record Register(
        @Positive Long schoolId,
        @Pattern(regexp = WITHOUT_NUL) @CodePointLength(max = 255) String schoolName,
        @Pattern(regexp = WITHOUT_NUL) @CodePointLength(max = 50) String shortName,
        @Pattern(regexp = WITHOUT_NUL) @CodePointLength(max = 255) String remark,
        @Pattern(regexp = WITHOUT_NUL) String logoFileId,
        List<@NotNull @Valid Link> links
    ) {

        @AssertTrue public boolean isLinkLengthValid() {
            return links == null || links.stream().allMatch(link -> link == null || link.fitsSchoolRegister());
        }

        @AssertTrue public boolean isRegistrationValid() {
            if (schoolId == null) {
                return schoolName != null && !normalizeSchoolName(schoolName).isEmpty()
                    && logoFileId != null && !logoFileId.isBlank();
            }
            return schoolName == null && shortName == null && remark == null && logoFileId == null && links == null;
        }

        public CreateSchoolCommand toCommand() {
            return CreateSchoolCommand.builder().schoolName(normalizeSchoolName(schoolName))
                .shortName(shortName).remark(remark).logoImageId(logoFileId)
                .links(links == null ? List.of() : commands(links)).build();
        }
    }

    public record Update(
        @Pattern(regexp = WITHOUT_NUL) @CodePointLength(max = 255) String schoolName,
        @Pattern(regexp = WITHOUT_NUL) @CodePointLength(max = 255) String shortName,
        @Pattern(regexp = WITHOUT_NUL) String remark,
        @Pattern(regexp = WITHOUT_NUL) String logoFileId,
        boolean removeLogo,
        List<@NotNull @Valid Link> links,
        @Schema(format = "uuid") @Pattern(regexp = REVISION_PATTERN) String revision
    ) {

        @AssertTrue public boolean isSchoolNameValid() {
            return schoolName == null || !normalizeSchoolName(schoolName).isEmpty();
        }

        @AssertTrue public boolean isLogoChangeValid() {
            return !removeLogo || logoFileId == null;
        }

        public UpdateSchoolCommand toCommand() {
            return new UpdateSchoolCommand(normalizeSchoolName(schoolName), shortName, null, remark,
                logoFileId, commands(links));
        }
    }

    public record Link(
        @NotBlank @Pattern(regexp = WITHOUT_NUL) String title,
        @NotNull SchoolLinkType type,
        @NotBlank @Pattern(regexp = WITHOUT_NUL) String url
    ) {
        private boolean fitsSchoolRegister() {
            return (title == null || title.codePointCount(0, title.length()) <= 255)
                && (url == null || url.codePointCount(0, url.length()) <= 255);
        }

        SchoolLinkCommand toCommand() {
            return new SchoolLinkCommand(title, type, url);
        }
    }

    private static List<SchoolLinkCommand> commands(List<Link> links) {
        return links == null ? null : links.stream().map(Link::toCommand).toList();
    }
}
