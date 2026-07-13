package com.serasa.grain.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlateUtilsTest {

    @Test
    void normalizeRemovesHyphenAndSpaces() {
        assertThat(PlateUtils.normalize("abc-1d23")).isEqualTo("ABC1D23");
        assertThat(PlateUtils.normalize(" ABC 1D23 ")).isEqualTo("ABC1D23");
    }

    @Test
    void rejectNullOrBlankPlate() {
        assertThatThrownBy(() -> PlateUtils.normalize(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("obrigatória");
        assertThatThrownBy(() -> PlateUtils.normalize("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
