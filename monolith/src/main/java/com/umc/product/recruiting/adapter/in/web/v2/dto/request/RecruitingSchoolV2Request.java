package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import java.util.List;
import java.util.UUID;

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
import jakarta.validation.constraints.Size;

public final class RecruitingSchoolV2Request {

    public static final String REVISION_PATTERN = "(?i)[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}";

    public static UUID parseRevision(String revision) {
        return revision == null ? null : UUID.fromString(revision);
    }

    private RecruitingSchoolV2Request() {
    }

    public record Register(@Positive Long schoolId, @Size(max = 255) String schoolName,
                           @Size(max = 255) String shortName, String remark,
                           String logoFileId, List<@NotNull @Valid Link> links) {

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

    public record Update(@Pattern(regexp = "(?s).*\\S.*") @Size(max = 255) String schoolName,
                         @Size(max = 255) String shortName, String remark, String logoFileId,
                         boolean removeLogo, List<@NotNull @Valid Link> links,
                         @Schema(format = "uuid") @Pattern(regexp = REVISION_PATTERN) String revision) {

        @AssertTrue public boolean isLogoChangeValid() {
            return !removeLogo || logoFileId == null;
        }

        public UpdateSchoolCommand toCommand() {
            return new UpdateSchoolCommand(schoolName == null ? null : schoolName.strip(), shortName, null, remark,
                logoFileId, commands(links));
        }
    }

    public record Link(@NotBlank String title, @NotNull SchoolLinkType type, @NotBlank String url) {
        SchoolLinkCommand toCommand() {
            return new SchoolLinkCommand(title, type, url);
        }
    }

    private static List<SchoolLinkCommand> commands(List<Link> links) {
        return links == null ? null : links.stream().map(Link::toCommand).toList();
    }
}
