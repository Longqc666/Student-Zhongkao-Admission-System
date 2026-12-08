package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.RunParams;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GradientLineTest {
    private final RunParams params = new RunParams(720, 40, 600, 810);

    @Test
    void 边界分数归入正确梯度() {
        assertThat(GradientLine.bucket(720, params)).isEqualTo(1);
        assertThat(GradientLine.bucket(719, params)).isEqualTo(2);
        assertThat(GradientLine.bucket(680, params)).isEqualTo(2);
        assertThat(GradientLine.bucket(679, params)).isEqualTo(3);
        assertThat(GradientLine.bucket(640, params)).isEqualTo(3);
        assertThat(GradientLine.bucket(639, params)).isEqualTo(4);
        assertThat(GradientLine.bucket(600, params)).isEqualTo(4);
        assertThat(GradientLine.bucket(599, params)).isEqualTo(0);
    }

    @Test
    void 最大梯度与下界一致() {
        assertThat(GradientLine.maxBucket(params)).isEqualTo(4);
        assertThat(GradientLine.lowerBound(1, params)).isEqualTo(720);
        assertThat(GradientLine.lowerBound(2, params)).isEqualTo(680);
        assertThat(GradientLine.lowerBound(3, params)).isEqualTo(640);
        assertThat(GradientLine.lowerBound(4, params)).isEqualTo(600);
    }

    @Test
    void G1等于L时只有第一梯度() {
        RunParams equal = new RunParams(600, 40, 600, 810);
        assertThat(GradientLine.maxBucket(equal)).isEqualTo(1);
        assertThat(GradientLine.bucket(600, equal)).isEqualTo(1);
        assertThat(GradientLine.bucket(599, equal)).isZero();
    }
}
