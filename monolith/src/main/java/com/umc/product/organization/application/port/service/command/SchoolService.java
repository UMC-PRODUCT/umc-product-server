package com.umc.product.organization.application.port.service.command;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.command.EvictAuthoritySnapshotCacheUseCase;
import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.organization.application.port.in.command.ManageSchoolUseCase;
import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand;
import com.umc.product.organization.application.port.in.command.dto.UpdateSchoolCommand;
import com.umc.product.organization.application.port.out.command.SaveChapterSchoolPort;
import com.umc.product.organization.application.port.out.command.SaveSchoolPort;
import com.umc.product.organization.application.port.out.query.LoadChapterPort;
import com.umc.product.organization.application.port.out.query.LoadGisuPort;
import com.umc.product.organization.application.port.out.query.LoadSchoolPort;
import com.umc.product.organization.domain.Chapter;
import com.umc.product.organization.domain.School;
import com.umc.product.organization.domain.SchoolLink;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class SchoolService implements ManageSchoolUseCase {

    private final LoadChapterPort loadChapterPort;
    private final LoadGisuPort loadGisuPort;
    private final LoadSchoolPort loadSchoolPort;
    private final SaveSchoolPort saveSchoolPort;
    private final SaveChapterSchoolPort saveChapterSchoolPort;
    private final GetMemberUseCase getMemberUseCase;
    private final EvictAuthoritySnapshotCacheUseCase evictAuthoritySnapshotCacheUseCase;

    @Override
    public Long create(CreateSchoolCommand command) {

        School newSchool = School.create(command.schoolName(), command.shortName(), command.remark());
        newSchool.updateLogoImageId(command.logoImageId());

        List<SchoolLink> links = command.links().stream()
            .map(linkCommand -> linkCommand.toEntity(newSchool))
            .toList();

        newSchool.updateLinks(links);

        School savedSchool = saveSchoolPort.save(newSchool);

        return savedSchool.getId();
    }

    public void updateSchool(Long schoolId, UpdateSchoolCommand command) {
        Chapter targetChapter = command.chapterId() == null ? null : lockGisusForSchoolMove(command.chapterId());
        School school = loadSchoolPort.findById(schoolId);

        school.updateName(command.schoolName());
        school.updateShortName(command.shortName());
        school.updateRemark(command.remark());
        school.updateLogoImageId(command.logoImageId());

        if (command.links() != null) {
            List<SchoolLink> newLinks = command.links().stream()
                .map(linkCommand -> linkCommand.toEntity(school))
                .toList();
            school.updateLinks(newLinks);
        }

        if (targetChapter != null) {
            school.updateChapterSchool(targetChapter);
            evictAuthoritySnapshotsBySchoolId(schoolId);
        }
    }

    @Override
    public void deleteSchools(List<Long> schoolIds) {

        if (schoolIds == null || schoolIds.isEmpty()) {
            return;
        }

        Set<Long> memberIds = listMemberIdsBySchoolIds(schoolIds);

        saveChapterSchoolPort.deleteAllBySchoolIds(schoolIds);
        saveSchoolPort.deleteAllLinksBySchoolIds(schoolIds);
        saveSchoolPort.deleteAllByIds(schoolIds);
        evictAuthoritySnapshotCacheUseCase.evictByMemberIds(memberIds);
    }

    private Chapter lockGisusForSchoolMove(Long chapterId) {
        // 기존 API는 활성 기수에서 배정을 해제하고, 대상 지부의 기수에 배정합니다.
        var activeGisu = loadGisuPort.findActiveGisuWithLock();
        Chapter chapter = loadChapterPort.findById(chapterId);
        Long targetGisuId = chapter.getGisu().getId();
        if (activeGisu.filter(gisu -> gisu.getId().equals(targetGisuId)).isEmpty()) {
            loadGisuPort.getByIdForUpdate(targetGisuId);
            loadChapterPort.validateExists(chapterId);
        }
        return chapter;
    }

    private void evictAuthoritySnapshotsBySchoolId(Long schoolId) {
        evictAuthoritySnapshotCacheUseCase.evictByMemberIds(getMemberUseCase.listIdsBySchoolId(schoolId));
    }

    private Set<Long> listMemberIdsBySchoolIds(List<Long> schoolIds) {
        Set<Long> schoolIdSet = schoolIds.stream()
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

        if (schoolIdSet.isEmpty()) {
            return Set.of();
        }

        return getMemberUseCase.listIdsBySchoolIds(schoolIdSet).values().stream()
            .flatMap(Set::stream)
            .collect(Collectors.toSet());
    }
}
