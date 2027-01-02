package com.umc.product.recruiting.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.application.port.in.query.ListChallengerRoleUseCase;
import com.umc.product.authorization.application.port.in.query.dto.ChallengerRoleInfo;
import com.umc.product.challenger.application.port.in.query.GetChallengerUseCase;
import com.umc.product.challenger.application.port.in.query.dto.ChallengerBasicInfo;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.common.domain.enums.ChallengerRoleType;
import com.umc.product.common.domain.enums.ChallengerStatus;
import com.umc.product.member.application.port.in.query.CheckMemberExistenceUseCase;
import com.umc.product.organization.application.port.in.command.ManageGisuUseCase;
import com.umc.product.organization.application.port.in.query.GetChapterUseCase;

@ExtendWith(MockitoExtension.class)
class RecruitingSettingsRoleSelectionTest {

    @Mock
    private ListChallengerRoleUseCase roles;

    @Mock
    private CheckMemberExistenceUseCase members;

    @Mock
    private GetChallengerUseCase challengers;

    @Mock
    private CheckChallengerAuthorityUseCase authority;

    @Mock
    private ManageGisuUseCase gisus;

    @Mock
    private GetChapterUseCase chapters;

    @Test
    @DisplayName("기수 목록과 생성에 사용할 직책은 선택한 ID와 그 소유자만 조회한다")
    void 선택한_직책과_그_소유자만_조회한다() {
        // given
        var roleSelection = new RecruitingSettingsRoleSelection(authority, roles, members, challengers,
            Optional.empty(), gisus, chapters);
        Long memberId = 1L;
        Long challengerId = 2L;
        Long roleId = 3L;
        Long gisuId = 4L;
        given(members.existsById(memberId)).willReturn(true);
        given(roles.getById(roleId)).willReturn(ChallengerRoleInfo.builder()
            .id(roleId)
            .challengerId(challengerId)
            .roleType(ChallengerRoleType.CENTRAL_PRESIDENT)
            .gisuId(gisuId)
            .build());
        given(challengers.listBasicByIds(Set.of(challengerId))).willReturn(List.of(
            new ChallengerBasicInfo(challengerId, memberId, gisuId, ChallengerPart.WEB_PRODUCT_ENGINEER, false,
                ChallengerStatus.ACTIVE)));

        // when
        var selected = roleSelection.selectForGlobalSettings(memberId, roleId);

        // then
        assertThat(selected.gisuId()).isEqualTo(gisuId);
        assertThat(selected.centralCore()).isTrue();
        verify(roles).getById(roleId);
        verify(challengers).listBasicByIds(Set.of(challengerId));
        verifyNoMoreInteractions(roles, challengers);
    }
}
