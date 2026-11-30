package com.umc.product.member.application.service;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.umc.product.challenger.application.port.in.query.GetChallengerUseCase;
import com.umc.product.challenger.application.port.in.query.dto.ChallengerBasicInfo;
import com.umc.product.member.application.port.in.query.GetMemberDisplayProfilesUseCase;
import com.umc.product.member.application.port.in.query.dto.MemberDisplayProfileInfo;
import com.umc.product.member.application.port.out.LoadMemberPort;
import com.umc.product.member.domain.Member;
import com.umc.product.organization.application.port.in.query.GetChapterUseCase;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.GetSchoolUseCase;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterInfo;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.storage.application.port.in.query.GetFileUseCase;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberDisplayProfileQueryService implements GetMemberDisplayProfilesUseCase {
    private final LoadMemberPort loadMemberPort;
    private final GetChallengerUseCase getChallengerUseCase;
    private final GetGisuUseCase getGisuUseCase;
    private final GetChapterUseCase getChapterUseCase;
    private final GetSchoolUseCase getSchoolUseCase;
    private final GetFileUseCase getFileUseCase;

    @Override
    public Map<Long, MemberDisplayProfileInfo> findDisplayProfilesByIds(Set<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        List<Member> members = loadMemberPort.findAllByIds(memberIds);
        List<String> imageIds = members.stream().map(Member::getProfileImageId)
            .filter(Objects::nonNull).distinct().toList();
        Map<String, String> imageUrls = imageIds.isEmpty() ? Map.of() : getFileUseCase.getFileLinks(imageIds);

        Map<Long, Long> latestGisuIds = findLatestGisuIds(memberIds);
        Set<Long> schoolIds = members.stream().map(Member::getSchoolId)
            .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> schools = getSchoolUseCase.findNamesByIds(schoolIds);
        Map<Long, Map<Long, ChapterInfo>> chapters =
            getChapterUseCase.getChapterMapByGisuIdsAndSchoolIds(new HashSet<>(latestGisuIds.values()), schoolIds);

        Map<Long, MemberDisplayProfileInfo> profiles = new HashMap<>();
        for (Member member : members) {
            Long gisuId = latestGisuIds.get(member.getId());
            Long schoolId = member.getSchoolId();
            // 활동 이력이나 배정된 지부가 없으면 회원의 학교명을 쓴다.
            String organizationName = schoolId == null ? null : schools.get(schoolId);
            if (gisuId != null && schoolId != null) {
                ChapterInfo chapter = chapters.getOrDefault(gisuId, Map.of()).get(schoolId);
                if (chapter != null && StringUtils.hasText(chapter.name())) {
                    organizationName = chapter.name();
                }
            }
            String imageUrl = member.getProfileImageId() == null ? null : imageUrls.get(member.getProfileImageId());
            profiles.put(member.getId(), new MemberDisplayProfileInfo(
                member.getId(), member.getName(), member.getNickname(), imageUrl, organizationName));
        }
        return profiles;
    }

    private Map<Long, Long> findLatestGisuIds(Set<Long> memberIds) {
        Map<Long, List<ChallengerBasicInfo>> histories = getChallengerUseCase.getAllBasicByMemberIds(memberIds);
        Set<Long> gisuIds = histories.values().stream().flatMap(Collection::stream)
            .map(ChallengerBasicInfo::gisuId).collect(Collectors.toSet());
        if (gisuIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> generations = getGisuUseCase.getByIds(gisuIds).stream()
            .collect(Collectors.toMap(GisuInfo::gisuId, GisuInfo::generation));
        Map<Long, Long> latest = new HashMap<>();
        histories.forEach((memberId, records) -> records.stream().map(ChallengerBasicInfo::gisuId)
            .filter(generations::containsKey)
            .max(Comparator.comparing(generations::get))
            .ifPresent(gisuId -> latest.put(memberId, gisuId)));
        return latest;
    }
}
