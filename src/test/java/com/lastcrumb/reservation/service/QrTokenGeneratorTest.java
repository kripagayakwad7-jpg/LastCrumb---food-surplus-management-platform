package com.lastcrumb.reservation.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class QrTokenGeneratorTest {

    @Test
    void generatesUniqueUrlSafeTokens() {
        QrTokenGenerator generator = new QrTokenGenerator();

        String first = generator.generate();
        String second = generator.generate();

        assertThat(first).isNotBlank().matches("^[A-Za-z0-9_-]+$");
        assertThat(first).isNotEqualTo(second);
    }
}
