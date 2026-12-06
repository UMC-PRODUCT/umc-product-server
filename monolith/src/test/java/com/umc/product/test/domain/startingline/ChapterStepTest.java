package com.umc.product.test.domain.startingline;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.umc.product.test.domain.startingline.ChapterStep.ChapterState;

@DisplayName("출발선 지부 다음 단계")
class ChapterStepTest {

    @Test
    @DisplayName("디자인 차수, 디자이너, 개발자 차수 순서로 빠진 것부터 채운다")
    void fillsMissingPartsInOrder() {
        assertThat(ChapterStep.next(new ChapterState(false, 0, false)))
            .contains(ChapterStep.INSERT_DESIGN_ROUNDS);
        assertThat(ChapterStep.next(new ChapterState(true, 2, false)))
            .contains(ChapterStep.PLACE_DESIGNERS);
        assertThat(ChapterStep.next(new ChapterState(true, 1, true)))
            .contains(ChapterStep.PLACE_DESIGNERS);
        assertThat(ChapterStep.next(new ChapterState(true, 0, false)))
            .contains(ChapterStep.REGISTER_DEVELOPER_ROUNDS);
    }

    @Test
    @DisplayName("모두 갖춘 지부는 할 일이 없다")
    void doneWhenEverythingExists() {
        assertThat(ChapterStep.next(new ChapterState(true, 0, true))).isEmpty();
    }
}
