package com.umc.product.authorization.application.service.query;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.application.port.in.query.GetChallengerRoleUseCase;
import com.umc.product.authorization.application.port.in.query.ListChallengerRoleUseCase;
import com.umc.product.authorization.application.port.in.query.dto.ChallengerRoleBasicInfo;
import com.umc.product.authorization.application.port.in.query.dto.ChallengerRoleInfo;
import com.umc.product.authorization.application.port.in.query.dto.MemberReadAccessInfo;
import com.umc.product.authorization.application.port.out.LoadChallengerRolePort;
import com.umc.product.authorization.domain.ChallengerRole;
import com.umc.product.authorization.domain.SystemRoleType;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.common.domain.enums.ChallengerRoleType;
import com.umc.product.common.domain.enums.OrganizationType;
import com.umc.product.member.application.port.in.query.CheckMemberExistenceUseCase;
import com.umc.product.member.application.port.in.query.ListMemberSystemRoleUseCase;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 사용자의 역할 정보를 조회하는 Query Service
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Slf4j
public class ChallengerRoleQueryService implements
    ListChallengerRoleUseCase,
    CheckChallengerAuthorityUseCase,
    GetChallengerRoleUseCase {

    private final LoadChallengerRolePort loadChallengerRolePort;

    private final GetGisuUseCase getGisuUseCase;

    private final ListMemberSystemRoleUseCase listMemberSystemRoleUseCase;

    private final CheckMemberExistenceUseCase checkMemberExistenceUseCase;

    private ChallengerRoleInfo getChallengerRoleInfoFromEntity(ChallengerRole role) {
        return ChallengerRoleInfo.from(
            role, getGisuUseCase.getById(role.getGisuId())
        );
    }

    @Override
    public ChallengerRoleInfo getById(Long challengerRoleId) {
        return getChallengerRoleInfoFromEntity(
            loadChallengerRolePort.getById(challengerRoleId)
        );
    }

    @Override
    public List<ChallengerRoleInfo> listByMemberId(Long memberId) {
        List<ChallengerRole> roles = loadChallengerRolePort.findByMemberId(memberId);
        if (roles.isEmpty()) {
            return List.of();
        }
        Set<Long> gisuIds = roles.stream().map(ChallengerRole::getGisuId).collect(Collectors.toSet());
        Map<Long, GisuInfo> gisus = getGisuUseCase.getByIds(gisuIds).stream()
            .collect(Collectors.toMap(GisuInfo::gisuId, gisu -> gisu));
        return roles.stream().map(role -> {
            GisuInfo gisu = gisus.get(role.getGisuId());
            return ChallengerRoleInfo.from(role, gisu != null ? gisu : getGisuUseCase.getById(role.getGisuId()));
        }).toList();
    }

    @Override
    public List<ChallengerRoleBasicInfo> listBasicByMemberId(Long memberId) {
        return loadChallengerRolePort.findByMemberId(memberId).stream()
            .map(ChallengerRoleBasicInfo::from)
            .toList();
    }

    @Override
    public List<ChallengerRoleInfo> listByMemberIdAndGisuId(Long memberId, Long gisuId) {
        if (gisuId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "gisuId는 null일 수 없습니다.");
        }

        List<ChallengerRole> roles = loadChallengerRolePort.findRolesByMemberIdAndGisuId(memberId, gisuId);
        if (roles.isEmpty()) {
            return List.of();
        }
        GisuInfo gisu = getGisuUseCase.getById(gisuId);
        return roles.stream().map(role -> ChallengerRoleInfo.from(role, gisu)).toList();
    }

    @Override
    public boolean isSuperAdmin(Long memberId) {
        if (!memberExists(memberId)) {
            return false;
        }
        return hasSystemSuperAdmin(memberId);
    }

    @Override
    public boolean isUmcProduct(Long memberId) {
        if (!memberExists(memberId)) {
            return false;
        }
        Set<SystemRoleType> systemRoles = listSystemRoles(memberId);
        return systemRoles.contains(SystemRoleType.SUPER_ADMIN) || systemRoles.contains(SystemRoleType.UMC_PRODUCT);
    }

    @Override
    public List<ChallengerRoleInfo> listByChallengerIdsAndGisuId(Set<Long> challengerIds, Long gisuId) {
        if (challengerIds.isEmpty()) {
            return List.of();
        }
        var gisu = getGisuUseCase.getById(gisuId);
        return loadChallengerRolePort.findByChallengerIdIn(challengerIds).stream()
            .filter(role -> gisuId.equals(role.getGisuId()))
            .map(role -> ChallengerRoleInfo.from(role, gisu))
            .toList();
    }

    private boolean memberExists(Long memberId) {
        return checkMemberExistenceUseCase.existsById(memberId);
    }

    private boolean hasSystemSuperAdmin(Long memberId) {
        return listSystemRoles(memberId).contains(SystemRoleType.SUPER_ADMIN);
    }

    private Set<SystemRoleType> listSystemRoles(Long memberId) {
        return listMemberSystemRoleUseCase.listByMemberId(memberId).stream()
            .map(role -> SystemRoleType.from(role.roleType()))
            .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public boolean isCentralCoreInAnyGisu(Long memberId) {
        if (!memberExists(memberId)) {
            return false;
        }
        if (hasSystemSuperAdmin(memberId)) {
            return true;
        }
        List<ChallengerRole> roles = loadChallengerRolePort.findByMemberId(memberId);

        return roles.stream()
            .map(ChallengerRole::getChallengerRoleType)
            .anyMatch(ChallengerRoleType::isAtLeastCentralCore);
    }

    @Override
    public boolean isCentralMemberInAnyGisu(Long memberId) {
        if (!memberExists(memberId)) {
            return false;
        }
        if (hasSystemSuperAdmin(memberId)) {
            return true;
        }
        List<ChallengerRole> roles = loadChallengerRolePort.findByMemberId(memberId);

        return roles.stream()
            .map(ChallengerRole::getChallengerRoleType)
            .anyMatch(ChallengerRoleType::isAtLeastCentralMember);
    }

    @Override
    public boolean isSchoolCoreInAnyGisu(Long memberId, Long schoolId) {
        if (schoolId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "schoolId는 null일 수 없습니다.");
        }
        if (!memberExists(memberId)) {
            return false;
        }
        if (hasSystemSuperAdmin(memberId)) {
            return true;
        }

        List<ChallengerRole> roles = loadChallengerRolePort.findByMemberId(memberId);

        return roles.stream()
            .filter(role -> role.getOrganizationType() == OrganizationType.SCHOOL)
            .filter(role -> role.getOrganizationId().equals(schoolId))
            .map(ChallengerRole::getChallengerRoleType)
            .anyMatch(ChallengerRoleType::isAtLeastSchoolCore);
    }

    @Override
    public boolean isSchoolAdminInAnyGisu(Long memberId, Long schoolId) {
        if (schoolId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "schoolId는 null일 수 없습니다.");
        }
        if (!memberExists(memberId)) {
            return false;
        }
        if (hasSystemSuperAdmin(memberId)) {
            return true;
        }

        List<ChallengerRole> roles = loadChallengerRolePort.findByMemberId(memberId);

        return roles.stream()
            .filter(role -> role.getOrganizationType() == OrganizationType.SCHOOL)
            .filter(role -> role.getOrganizationId().equals(schoolId))
            .map(ChallengerRole::getChallengerRoleType)
            .anyMatch(ChallengerRoleType::isAtLeastSchoolAdmin);
    }

    @Override
    public boolean isChapterPresidentInAnyGisu(Long memberId, Long chapterId) {
        if (chapterId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "chapterId는 null일 수 없습니다.");
        }
        if (!memberExists(memberId)) {
            return false;
        }
        if (hasSystemSuperAdmin(memberId)) {
            return true;
        }

        List<ChallengerRole> roles = loadChallengerRolePort.findByMemberId(memberId);

        return roles.stream()
            .filter(role -> role.getOrganizationType() == OrganizationType.CHAPTER)
            .filter(role -> role.getOrganizationId().equals(chapterId))
            .map(ChallengerRole::getChallengerRoleType)
            .anyMatch(roleType -> roleType == ChallengerRoleType.CHAPTER_PRESIDENT);
    }

    @Override
    public boolean hasRoleTypeInGisu(Long memberId, Long gisuId, ChallengerRoleType role) {
        if (gisuId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "gisuId는 null일 수 없습니다.");
        }
        if (role == null) {
            return false;
        }
        if (!memberExists(memberId)) {
            return false;
        }

        List<ChallengerRole> roles = loadChallengerRolePort.findRolesByMemberIdAndGisuId(memberId, gisuId);

        return roles.stream()
            .anyMatch(r -> r.getChallengerRoleType() == role);
    }

    @Override
    public boolean hasAnyRoleTypeInGisu(Long memberId, Long gisuId, ChallengerRoleType... roles) {
        if (gisuId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "gisuId는 null일 수 없습니다.");
        }
        if (roles == null || roles.length == 0) {
            return false;
        }
        if (!memberExists(memberId)) {
            return false;
        }

        Set<ChallengerRoleType> targetRoles = Arrays.stream(roles).collect(Collectors.toSet());
        List<ChallengerRole> memberRoles = loadChallengerRolePort.findRolesByMemberIdAndGisuId(memberId, gisuId);

        return memberRoles.stream()
            .map(ChallengerRole::getChallengerRoleType)
            .anyMatch(targetRoles::contains);
    }

    @Override
    public boolean hasAllRoleTypeInGisu(Long memberId, Long gisuId, ChallengerRoleType... roles) {
        if (gisuId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "gisuId는 null일 수 없습니다.");
        }
        if (!memberExists(memberId)) {
            return false;
        }
        if (roles == null || roles.length == 0) {
            return true;
        }

        Set<ChallengerRoleType> targetRoles = Arrays.stream(roles).collect(Collectors.toSet());
        List<ChallengerRole> memberRoles = loadChallengerRolePort.findRolesByMemberIdAndGisuId(memberId, gisuId);

        Set<ChallengerRoleType> memberRoleTypes = memberRoles.stream()
            .map(ChallengerRole::getChallengerRoleType)
            .collect(Collectors.toSet());

        return memberRoleTypes.containsAll(targetRoles);
    }

    @Override
    public boolean isCentralCoreInGisu(Long memberId, Long gisuId) {
        if (gisuId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "gisuId는 null일 수 없습니다.");
        }
        if (!memberExists(memberId)) {
            return false;
        }
        if (hasSystemSuperAdmin(memberId)) {
            return true;
        }

        List<ChallengerRole> roles = loadChallengerRolePort.findRolesByMemberIdAndGisuId(memberId, gisuId);

        return roles.stream()
            .map(ChallengerRole::getChallengerRoleType)
            .anyMatch(ChallengerRoleType::isAtLeastCentralCore);
    }

    @Override
    public Map<Long, List<ChallengerRoleType>> mapRoleTypesByChallengerIds(Set<Long> challengerIds) {
        if (challengerIds == null || challengerIds.isEmpty()) {
            return Map.of();
        }

        return loadChallengerRolePort.findByChallengerIdIn(challengerIds).stream()
            .collect(Collectors.groupingBy(
                ChallengerRole::getChallengerId,
                Collectors.mapping(ChallengerRole::getChallengerRoleType, Collectors.toList())
            ));
    }

    @Override
    public Set<ChallengerPart> listResponsiblePartsByMemberIdAndGisuId(Long memberId, Long gisuId) {
        return loadChallengerRolePort.findRolesByMemberIdAndGisuId(memberId, gisuId).stream()
            .map(ChallengerRole::getResponsiblePart)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    }

    @Override
    public boolean isCentralMemberInGisu(Long memberId, Long gisuId) {
        if (gisuId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "gisuId는 null일 수 없습니다.");
        }
        if (!memberExists(memberId)) {
            return false;
        }
        if (hasSystemSuperAdmin(memberId)) {
            return true;
        }

        List<ChallengerRole> roles = loadChallengerRolePort.findRolesByMemberIdAndGisuId(memberId, gisuId);

        return roles.stream()
            .map(ChallengerRole::getChallengerRoleType)
            .anyMatch(ChallengerRoleType::isAtLeastCentralMember);
    }

    @Override
    public boolean isSchoolCoreInGisu(Long memberId, Long gisuId, Long schoolId) {
        if (gisuId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "gisuId는 null일 수 없습니다.");
        }
        if (schoolId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "schoolId는 null일 수 없습니다.");
        }
        if (!memberExists(memberId)) {
            return false;
        }
        if (hasSystemSuperAdmin(memberId)) {
            return true;
        }

        List<ChallengerRole> roles = loadChallengerRolePort.findRolesByMemberIdAndGisuId(memberId, gisuId);

        return roles.stream()
            .filter(role -> role.getOrganizationType() == OrganizationType.SCHOOL)
            .filter(role -> role.getOrganizationId().equals(schoolId))
            .map(ChallengerRole::getChallengerRoleType)
            .anyMatch(ChallengerRoleType::isAtLeastSchoolCore);
    }

    @Override
    public boolean isSchoolAdminInGisu(Long memberId, Long gisuId, Long schoolId) {
        if (gisuId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "gisuId는 null일 수 없습니다.");
        }
        if (schoolId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "schoolId는 null일 수 없습니다.");
        }
        if (!memberExists(memberId)) {
            return false;
        }
        if (hasSystemSuperAdmin(memberId)) {
            return true;
        }

        List<ChallengerRole> roles = loadChallengerRolePort.findRolesByMemberIdAndGisuId(memberId, gisuId);

        return roles.stream()
            .filter(role -> role.getOrganizationType() == OrganizationType.SCHOOL)
            .filter(role -> role.getOrganizationId().equals(schoolId))
            .map(ChallengerRole::getChallengerRoleType)
            .anyMatch(ChallengerRoleType::isAtLeastSchoolAdmin);
    }

    @Override
    public boolean isChapterPresidentInGisu(Long memberId, Long gisuId, Long chapterId) {
        if (gisuId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "gisuId는 null일 수 없습니다.");
        }
        if (chapterId == null) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.INVALID_INPUT_VALUE,
                "chapterId는 null일 수 없습니다.");
        }
        if (!memberExists(memberId)) {
            return false;
        }
        if (hasSystemSuperAdmin(memberId)) {
            return true;
        }

        List<ChallengerRole> roles = loadChallengerRolePort.findRolesByMemberIdAndGisuId(memberId, gisuId);

        return roles.stream()
            .filter(role -> role.getOrganizationType() == OrganizationType.CHAPTER)
            .filter(role -> role.getOrganizationId().equals(chapterId))
            .map(ChallengerRole::getChallengerRoleType)
            .anyMatch(roleType -> roleType == ChallengerRoleType.CHAPTER_PRESIDENT);
    }

    @Override
    public MemberReadAccessInfo getMemberReadAccess(Long gisuId) {
        return new MemberReadAccessInfo(loadChallengerRolePort.mapRolesByMemberIncludingCentralCore(gisuId),
            listMemberSystemRoleUseCase.listSuperAdminMemberIds());
    }
}
