package com.umc.product.notice.application.service.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

import com.umc.product.authorization.application.port.out.SaveChallengerRolePort;
import com.umc.product.authorization.domain.ChallengerRole;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.common.domain.enums.ChallengerRoleType;
import com.umc.product.notice.application.port.in.command.ManageNoticeUseCase;
import com.umc.product.notice.application.port.in.command.dto.CreateNoticeCommand;
import com.umc.product.notice.application.port.out.LoadNoticeTargetPort;
import com.umc.product.notice.domain.NoticeTargetInfo;
import com.umc.product.notice.domain.enums.NoticeTab;
import com.umc.product.notice.domain.exception.NoticeDomainException;
import com.umc.product.notice.domain.exception.NoticeErrorCode;
import com.umc.product.organization.application.port.out.query.LoadGisuPort;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.ChallengerFixture;
import com.umc.product.support.fixture.ChapterFixture;
import com.umc.product.support.fixture.GisuFixture;
import com.umc.product.support.fixture.MemberFixture;
import com.umc.product.support.fixture.SchoolFixture;

@DisplayName("중앙 직책의 챌린저 공지 작성 범위")
class NoticeChallengerWritePermissionIntegrationTest extends IntegrationTestSupport {

    @Autowired private ManageNoticeUseCase notices;
    @Autowired private LoadNoticeTargetPort targets;
    @Autowired private SaveChallengerRolePort roles;
    @Autowired private LoadGisuPort gisus;
    @Autowired private GisuFixture gisuFixture;
    @Autowired private ChapterFixture chapters;
    @Autowired private SchoolFixture schools;
    @Autowired private MemberFixture members;
    @Autowired private ChallengerFixture challengers;

    private Long activeGisuId;
    private Long previousGisuId;
    private Long chapterId;
    private Long schoolId;
    private Long memberId;
    private Long challengerId;

    @BeforeEach
    void setUp() {
        activeGisuId = gisus.findActiveGisu().orElseGet(() -> gisuFixture.활성_기수(9711L)).getId();
        var previousGisu = gisuFixture.비활성_기수(9710L);
        previousGisuId = previousGisu.getId();
        var chapter = chapters.지부(previousGisu);
        chapterId = chapter.getId();
        schoolId = schools.지부에_소속된_학교("공지 대상 학교", chapter).getId();
        memberId = members.일반("공지작성자").getId();
        challengerId = challengers.웹(memberId, activeGisuId).getId();
    }

    @ParameterizedTest
    @EnumSource(value = ChallengerRoleType.class,
        names = {"CENTRAL_PRESIDENT", "CENTRAL_VICE_PRESIDENT", "CENTRAL_OPERATING_TEAM_MEMBER"})
    void 활성_기수_총괄단과_운영국원은_특정_기수의_조직과_파트를_지정하거나_전체_기수에_작성한다(ChallengerRoleType role) {
        // given
        roles.save(ChallengerRole.create(challengerId, role, null, null, activeGisuId));

        // when & then
        for (var parts : List.of(List.<ChallengerPart>of(), List.of(ChallengerPart.WEB_PRODUCT_ENGINEER))) {
            expectSaved(new NoticeTargetInfo(previousGisuId, null, null, parts, NoticeTab.CHALLENGER));
            expectSaved(new NoticeTargetInfo(previousGisuId, chapterId, null, parts, NoticeTab.CHALLENGER));
            expectSaved(new NoticeTargetInfo(previousGisuId, null, schoolId, parts, NoticeTab.CHALLENGER));
        }
        expectSaved(new NoticeTargetInfo(null, null, null, List.of(), NoticeTab.CHALLENGER));
        expectDenied(new NoticeTargetInfo(null, null, schoolId, List.of(), NoticeTab.CHALLENGER));
        expectDenied(new NoticeTargetInfo(activeGisuId, null, schoolId, List.of(), NoticeTab.SCHOOL_CORE));
    }

    @Test
    void 과거_운영국원이었던_현_교육국원은_전국_특정_기수_공지만_작성할_수_있다() {
        // given
        Long oldChallengerId = challengers.웹(memberId, previousGisuId).getId();
        roles.save(ChallengerRole.create(oldChallengerId, ChallengerRoleType.CENTRAL_OPERATING_TEAM_MEMBER,
            null, null, previousGisuId));
        roles.save(ChallengerRole.create(challengerId, ChallengerRoleType.CENTRAL_EDUCATION_TEAM_MEMBER,
            null, null, activeGisuId));

        // when & then
        expectSaved(new NoticeTargetInfo(previousGisuId, null, null, List.of(), NoticeTab.CHALLENGER));
        expectDenied(new NoticeTargetInfo(previousGisuId, chapterId, null, List.of(), NoticeTab.CHALLENGER));
        expectDenied(new NoticeTargetInfo(previousGisuId, null, schoolId, List.of(), NoticeTab.CHALLENGER));
        expectDenied(new NoticeTargetInfo(null, null, null, List.of(), NoticeTab.CHALLENGER));
    }

    @Test
    void 학교_회장을_겸임한_교육국원은_본교_작성_권한을_유지한다() {
        // given
        roles.save(ChallengerRole.create(challengerId, ChallengerRoleType.CENTRAL_EDUCATION_TEAM_MEMBER,
            null, null, activeGisuId));
        roles.save(ChallengerRole.create(challengerId, ChallengerRoleType.SCHOOL_PRESIDENT,
            schoolId, null, activeGisuId));

        // when & then
        expectSaved(new NoticeTargetInfo(activeGisuId, null, schoolId, List.of(), NoticeTab.CHALLENGER));
        expectSaved(new NoticeTargetInfo(null, null, schoolId, List.of(), NoticeTab.CHALLENGER));
        Long otherSchoolId = schools.학교("다른 학교").getId();
        expectDenied(new NoticeTargetInfo(activeGisuId, null, otherSchoolId, List.of(), NoticeTab.CHALLENGER));
    }

    private void expectSaved(NoticeTargetInfo target) {
        Long noticeId = notices.createNotice(command(target));
        assertThat(targets.findByNoticeId(noticeId).map(NoticeTargetInfo::from)).contains(target);
    }

    private void expectDenied(NoticeTargetInfo target) {
        assertThatThrownBy(() -> notices.createNotice(command(target)))
            .isInstanceOf(NoticeDomainException.class)
            .extracting("baseCode").isEqualTo(NoticeErrorCode.NO_WRITE_PERMISSION);
    }

    private CreateNoticeCommand command(NoticeTargetInfo target) {
        return new CreateNoticeCommand(memberId, "제목", "내용", false, false, target, null);
    }
}
