package com.catalog.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EmailsTest {

    @Test
    void rejectsValuesThatOnlyContainAt() {
        assertThat(Emails.isValid("ada@example.com")).isTrue();
        assertThat(Emails.isValid("ada@")).isFalse();
        assertThat(Emails.isValid("ada")).isFalse();
        assertThat(Emails.isValid("")).isFalse();
    }
}
