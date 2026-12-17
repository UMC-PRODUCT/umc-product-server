package com.umc.product.notice.adapter.out.persistence;

import static com.umc.product.challenger.domain.QChallenger.challenger;
import static com.umc.product.notice.domain.QNotice.notice;
import static com.umc.product.notice.domain.QNoticeRead.noticeRead;
import static com.umc.product.notice.domain.QNoticeTarget.noticeTarget;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.notice.application.port.in.query.dto.NoticeViewerInfo;
import com.umc.product.notice.domain.Notice;
import com.umc.product.notice.domain.NoticeClassification;
import com.umc.product.notice.domain.enums.NoticeTab;
import com.umc.product.notice.domain.enums.UpmsNoticeType;
import com.umc.product.notice.domain.exception.NoticeDomainException;
import com.umc.product.notice.domain.exception.NoticeErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Repository
@RequiredArgsConstructor
@Slf4j
public class NoticeQueryRepository {

    private final JPAQueryFactory queryFactory;

    public Page<Notice> findByClassification(
        NoticeClassification classification,
        NoticeViewerInfo viewerInfo,
        Pageable pageable) {

        BooleanExpression condition = buildCombinedCondition(classification, viewerInfo);
        List<Notice> content = getContentQuery(condition, null, pageable);
        Long total = getTotalCountQuery(condition, null);

        return new PageImpl<>(content, pageable, total != null ? total : 0L);
    }

    public Page<Notice> findByKeyword(
        String keyword,
        NoticeClassification classification,
        NoticeViewerInfo viewerInfo,
        Pageable pageable) {

        BooleanExpression condition = buildCombinedCondition(classification, viewerInfo);
        List<Notice> notices = getContentQuery(condition, keyword, pageable);
        Long total = getTotalCountQuery(condition, keyword);

        return new PageImpl<>(notices, pageable, total != null ? total : 0L);
    }

    public List<Long> findUnreadChallengerIdByNoticeId(Long noticeId) {
        return queryFactory
            .select(challenger.id)
            .from(challenger)
            .where(
                challenger.id.notIn(
                    JPAExpressions
                        .select(noticeRead.challengerId)
                        .from(noticeRead)
                        .where(noticeRead.notice.id.eq(noticeId))
                )
            )
            .fetch();
    }

    public Map<Long, Long> countReadsByNoticeIds(List<Long> noticeIds) {
        if (noticeIds == null || noticeIds.isEmpty()) {
            return Map.of();
        }

        List<Tuple> results = queryFactory
            .select(noticeRead.notice.id, noticeRead.count())
            .from(noticeRead)
            .where(noticeRead.notice.id.in(noticeIds))
            .groupBy(noticeRead.notice.id)
            .fetch();

        return results.stream()
            .collect(Collectors.toMap(
                tuple -> tuple.get(noticeRead.notice.id),
                tuple -> tuple.get(noticeRead.count())
            ));
    }

    // ========== PRIVATE ====================

    private BooleanExpression buildCombinedCondition(
        NoticeClassification classification,
        NoticeViewerInfo viewerInfo
    ) {
        if (classification.isChallengerQuery()) {
            return buildClassificationCondition(classification, viewerInfo)
                .and(upmsNoticeTypeEq(classification.upmsNoticeType()));
        }
        return buildStaffCondition(classification, viewerInfo)
            .and(upmsNoticeTypeEq(classification.upmsNoticeType()));
    }

    private BooleanExpression upmsNoticeTypeEq(UpmsNoticeType upmsNoticeType) {
        if (upmsNoticeType == null) {
            return null;
        }
        return notice.upmsNoticeType.eq(upmsNoticeType);
    }

    /**
     * 운영진 공지 조회 조건. targetNoticeTab 하한선 방식으로, viewerRole이 읽을 수 있는 역할 목록을 IN 조건으로 처리합니다.
     */
    private BooleanExpression buildStaffCondition(
        NoticeClassification classification,
        NoticeViewerInfo viewerInfo
    ) {
        NoticeTab viewerRole = viewerInfo.viewerRole();
        List<NoticeTab> readableRoles = NoticeTab.staffRolesReadableBy(viewerRole);

        BooleanExpression gisuMatch = noticeTarget.targetGisuId.eq(classification.gisuId());
        BooleanExpression rolesMatch = noticeTarget.targetNoticeTab.in(readableRoles);
        BooleanExpression partMatch = buildStaffPartCondition(classification, viewerInfo);

        // 필터를 지정하지 않으면 조회 권한 내 중앙·학교 운영진 공지를 함께 조회한다.
        BooleanExpression schoolMatch = buildStaffSchoolCondition(classification, viewerInfo);

        return isNotChallengerNotice().and(gisuMatch).and(rolesMatch).and(schoolMatch).and(partMatch);
    }

    private BooleanExpression buildStaffSchoolCondition(NoticeClassification classification,
                                                        NoticeViewerInfo viewerInfo) {
        if (classification.schoolId() != null) {
            return noticeTarget.targetSchoolId.eq(classification.schoolId());
        }
        if (viewerInfo.viewerRole() == NoticeTab.CENTRAL_MEMBER) {
            return Expressions.TRUE;
        }
        if (viewerInfo.isChapterPresident() || viewerInfo.schoolId() == null) {
            return noticeTarget.targetSchoolId.isNull();
        }
        return noticeTarget.targetSchoolId.isNull().or(noticeTarget.targetSchoolId.eq(viewerInfo.schoolId()));
    }

    /**
     * 운영진 공지 파트 조건. 명시한 파트 필터를 우선 적용하며, 교내 운영진은 본인 학교 공지를 파트 무관하게 조회합니다.
     */
    private BooleanExpression buildStaffPartCondition(NoticeClassification classification,
                                                      NoticeViewerInfo viewerInfo) {
        // 파트 지정 시: 역할 무관하게 해당 파트 공지만 (파트 미지정 공지 제외)
        if (classification.part() != null) {
            return targetPartContains(classification.part());
        }
        NoticeTab viewerRole = viewerInfo.viewerRole();
        // 총괄/중운/회장단 파트 미지정: 전체 보임
        if (viewerRole == NoticeTab.CENTRAL_MEMBER || viewerRole == NoticeTab.SCHOOL_CORE) {
            return Expressions.TRUE;
        }
        BooleanExpression partMatch = targetPartIsEmptyOrContainsAny(viewerInfo.memberParts());
        if (viewerRole == NoticeTab.SCHOOL_PART_LEADER && viewerInfo.schoolRoleSchoolId() != null) {
            return noticeTarget.targetSchoolId.eq(viewerInfo.schoolRoleSchoolId()).or(partMatch);
        }
        return partMatch;
    }

    /**
     * 운영진은 모든 파트의 챌린저 공지를, 일반 챌린저는 본인 파트와 파트 미지정 공지를 조회합니다.
     */
    private BooleanExpression buildChallengerPartCondition(NoticeViewerInfo viewerInfo) {
        NoticeTab viewerRole = viewerInfo.viewerRole();
        if (viewerRole == NoticeTab.CENTRAL_MEMBER
            || viewerRole == NoticeTab.SCHOOL_CORE
            || viewerRole == NoticeTab.SCHOOL_PART_LEADER) {
            return Expressions.TRUE;
        }
        return targetPartIsEmptyOrContainsAny(viewerInfo.memberParts());
    }

    private BooleanExpression buildClassificationCondition(
        NoticeClassification classification,
        NoticeViewerInfo viewerInfo
    ) {
        Long gisuId = classification.gisuId();
        Long chapterId = classification.chapterId();
        Long schoolId = classification.schoolId();
        ChallengerPart part = classification.part();

        boolean hasChapter = chapterId != null;
        boolean hasSchool = schoolId != null;
        boolean hasPart = part != null;

        if (gisuId == null) {
            throw new NoticeDomainException(NoticeErrorCode.INVALID_TARGET_SETTING, "공지 대상을 설정하려면 기수를 선택해주세요.");
        }

        log.debug("공지사항 조회 조건 제작: gisuId={}, chapterId={}, schoolId={}, part={}, memberParts={}, viewerRole={}",
            gisuId, chapterId, schoolId, part, viewerInfo.memberParts(), viewerInfo.viewerRole());

        BooleanExpression challengerNoticeOnly = isChallengerNotice();
        BooleanExpression gisuMatch = noticeTarget.targetGisuId.eq(gisuId)
            .or(noticeTarget.targetGisuId.isNull());

        if (!hasChapter && !hasSchool && !hasPart) {
            return challengerNoticeOnly
                .and(gisuMatch)
                .and(buildReadableOrganizationCondition(viewerInfo))
                .and(buildChallengerPartCondition(viewerInfo));
        }

        if (hasChapter && !hasSchool && !hasPart) {
            return challengerNoticeOnly
                .and(noticeTarget.targetGisuId.eq(gisuId))
                .and(noticeTarget.targetChapterId.eq(chapterId))
                .and(noticeTarget.targetSchoolId.isNull())
                .and(buildChallengerPartCondition(viewerInfo));
        }

        if (!hasChapter && hasSchool && !hasPart) {
            return challengerNoticeOnly
                .and(gisuMatch)
                .and(noticeTarget.targetChapterId.isNull())
                .and(noticeTarget.targetSchoolId.eq(schoolId))
                .and(buildChallengerPartCondition(viewerInfo));
        }

        if (hasPart) {
            BooleanExpression gisuAndPartMatch = challengerNoticeOnly
                .and(noticeTarget.targetGisuId.eq(gisuId))
                .and(targetPartContains(part))
                .and(buildChallengerPartCondition(viewerInfo));

            BooleanExpression scopeCondition = noticeTarget.targetChapterId.isNull()
                .and(noticeTarget.targetSchoolId.isNull());

            if (!hasChapter && !hasSchool && viewerInfo.isChapterPresident()) {
                scopeCondition = buildReadableOrganizationCondition(viewerInfo);
            }

            if (chapterId != null) {
                scopeCondition = scopeCondition.or(
                    noticeTarget.targetChapterId.eq(chapterId)
                        .and(noticeTarget.targetSchoolId.isNull())
                );
            }

            if (schoolId != null) {
                scopeCondition = scopeCondition.or(
                    noticeTarget.targetChapterId.isNull()
                        .and(noticeTarget.targetSchoolId.eq(schoolId))
                );
            }

            return gisuAndPartMatch.and(scopeCondition);
        }

        throw new NoticeDomainException(NoticeErrorCode.INVALID_TARGET_SETTING,
            "현재 입력: gisuId=" + gisuId + ", chapterId=" + chapterId + ", schoolId=" + schoolId + ", part=" + part);
    }

    private BooleanExpression isChallengerNotice() {
        return noticeTarget.targetNoticeTab.eq(NoticeTab.CHALLENGER);
    }

    private BooleanExpression buildReadableOrganizationCondition(NoticeViewerInfo viewerInfo) {
        if (viewerInfo.viewerRole() == NoticeTab.CENTRAL_MEMBER) {
            return Expressions.TRUE;
        }
        BooleanExpression condition = noticeTarget.targetChapterId.isNull()
            .and(noticeTarget.targetSchoolId.isNull());
        if (viewerInfo.isChapterPresident()) {
            condition = noticeTarget.targetSchoolId.isNull();
        } else if (viewerInfo.chapterId() != null) {
            condition = condition.or(noticeTarget.targetChapterId.eq(viewerInfo.chapterId())
                .and(noticeTarget.targetSchoolId.isNull()));
        }
        if (viewerInfo.isChapterPresident() && !viewerInfo.chapterSchoolIds().isEmpty()) {
            condition = condition.or(noticeTarget.targetChapterId.isNull()
                .and(noticeTarget.targetSchoolId.in(viewerInfo.chapterSchoolIds())));
        } else if (viewerInfo.schoolId() != null) {
            condition = condition.or(noticeTarget.targetChapterId.isNull()
                .and(noticeTarget.targetSchoolId.eq(viewerInfo.schoolId())));
        }
        return condition;
    }

    private BooleanExpression isNotChallengerNotice() {
        return noticeTarget.targetNoticeTab.ne(NoticeTab.CHALLENGER);
    }

    private BooleanExpression targetPartIsEmpty() {
        return Expressions.numberTemplate(Integer.class,
            "coalesce(cardinality({0}), 0)",
            noticeTarget.targetChallengerPart
        ).eq(0);
    }

    private BooleanExpression targetPartContains(ChallengerPart part) {
        return Expressions.numberTemplate(Integer.class,
            "coalesce(array_position({0}, {1}), 0)",
            noticeTarget.targetChallengerPart,
            Expressions.constant(part.name())
        ).gt(0);
    }

    private BooleanExpression targetPartIsEmptyOrContainsAny(Set<ChallengerPart> memberParts) {
        BooleanExpression isEmpty = targetPartIsEmpty();
        if (memberParts == null || memberParts.isEmpty()) {
            return isEmpty;
        }
        BooleanExpression containsAny = memberParts.stream()
            .map(this::targetPartContains)
            .reduce(BooleanExpression::or)
            .get();

        return isEmpty.or(containsAny);
    }

    private List<Notice> getContentQuery(BooleanExpression condition, String keyword, Pageable pageable) {
        return queryFactory
            .selectFrom(notice)
            .join(noticeTarget).on(noticeTarget.noticeId.eq(notice.id))
            .where(condition, keywordContains(keyword))
            .orderBy(notice.mustRead.desc(), notice.createdAt.desc())
            .offset(pageable.getOffset())
            .limit(pageable.getPageSize())
            .fetch();
    }

    private Long getTotalCountQuery(BooleanExpression condition, String keyword) {
        return queryFactory
            .select(notice.count())
            .from(notice)
            .join(noticeTarget).on(noticeTarget.noticeId.eq(notice.id))
            .where(condition, keywordContains(keyword))
            .fetchOne();
    }

    private BooleanExpression keywordContains(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        return notice.title.containsIgnoreCase(keyword)
            .or(notice.content.containsIgnoreCase(keyword));
    }
}
