package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import java.util.List;

import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand;
import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand.SchoolLinkCommand;
import com.umc.product.organization.application.port.in.command.dto.UpdateSchoolCommand;
import com.umc.product.organization.domain.enums.SchoolLinkType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public final class RecruitingSchoolV2Request {

    private static final String WITHOUT_NUL = "[^\\x00]*";

    private RecruitingSchoolV2Request() {
    }

    public record Register(
        @Positive Long schoolId,
        @Pattern(regexp = WITHOUT_NUL) @Size(max = 255) String schoolName,
        @Pattern(regexp = WITHOUT_NUL) @Size(max = 50) String shortName,
        @Pattern(regexp = WITHOUT_NUL) @Size(max = 255) String remark,
        @Pattern(regexp = WITHOUT_NUL) String logoFileId,
        List<@NotNull @Valid Link> links
    ) {

        @AssertTrue public boolean isLinkLengthValid() {
            return links == null || links.stream().allMatch(link -> link == null || link.fitsSchoolRegister());
        }

        @AssertTrue public boolean isRegistrationValid() {
            if (schoolId == null) {
                return schoolName != null && !schoolName.isBlank() && logoFileId != null && !logoFileId.isBlank();
            }
            return schoolName == null && shortName == null && remark == null && logoFileId == null && links == null;
        }

        public CreateSchoolCommand toCommand() {
            return CreateSchoolCommand.builder().schoolName(schoolName == null ? null : schoolName.strip())
                .shortName(shortName).remark(remark).logoImageId(logoFileId)
                .links(links == null ? List.of() : commands(links)).build();
        }
    }

    public record Update(
        @Pattern(regexp = WITHOUT_NUL) @Size(max = 255) String schoolName,
        @Pattern(regexp = WITHOUT_NUL) @Size(max = 255) String shortName,
        @Pattern(regexp = WITHOUT_NUL) String remark,
        @Pattern(regexp = WITHOUT_NUL) String logoFileId,
        boolean removeLogo,
        List<@NotNull @Valid Link> links
    ) {

        @AssertTrue public boolean isSchoolNameValid() {
            return schoolName == null || !schoolName.isBlank();
        }

        @AssertTrue public boolean isLogoChangeValid() {
            return !removeLogo || logoFileId == null;
        }

        public UpdateSchoolCommand toCommand() {
            return new UpdateSchoolCommand(schoolName == null ? null : schoolName.strip(), shortName, null, remark,
                logoFileId, commands(links));
        }
    }

    public record Link(
        @NotBlank @Pattern(regexp = WITHOUT_NUL) String title,
        @NotNull SchoolLinkType type,
        @NotBlank @Pattern(regexp = WITHOUT_NUL) String url
    ) {
        private boolean fitsSchoolRegister() {
            return (title == null || title.length() <= 255) && (url == null || url.length() <= 255);
        }

        SchoolLinkCommand toCommand() {
            return new SchoolLinkCommand(title, type, url);
        }
    }

    private static List<SchoolLinkCommand> commands(List<Link> links) {
        return links == null ? null : links.stream().map(Link::toCommand).toList();
    }
}
