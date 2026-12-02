package com.umc.product.test.domain.startingline;

import java.util.Optional;

/**
 * 지부 하나를 "디자인 매칭이 끝나고 개발자 매칭을 기다리는" 상태로 끌고 가는 단계. 매칭 차수가 하나라도 시작되면 TO를 고칠
 * 수 없으므로(PROJECT-0250) 프로젝트 공개가 끝나기 전에는 차수를 만들지 않는다.
 */
public enum ChapterStep {
    PUBLISH_PROJECTS,
    INSERT_DESIGN_ROUNDS,
    PLACE_DESIGNERS,
    REGISTER_DEVELOPER_ROUNDS;

    public static Optional<ChapterStep> next(ChapterState state) {
        if (!state.projectsPublished()) {
            return Optional.of(PUBLISH_PROJECTS);
        }
        if (!state.designRounds()) {
            return Optional.of(INSERT_DESIGN_ROUNDS);
        }
        if (state.missingDesigners() > 0) {
            return Optional.of(PLACE_DESIGNERS);
        }
        if (!state.developerRounds()) {
            return Optional.of(REGISTER_DEVELOPER_ROUNDS);
        }
        return Optional.empty();
    }

    /**
     * @param projectsPublished 프로젝트를 가질 PO 모두의 프로젝트가 공개됐는지
     * @param designRounds      지부에 기획-디자인 차수가 있는지
     * @param missingDesigners  아직 넣을 수 있는데 들어가지 않은 디자이너 수
     * @param developerRounds   지부에 기획-개발자 차수가 있는지
     */
    public record ChapterState(
        boolean projectsPublished,
        boolean designRounds,
        int missingDesigners,
        boolean developerRounds
    ) {
    }
}
