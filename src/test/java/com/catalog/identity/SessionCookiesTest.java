package com.catalog.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SessionCookiesTest {

    @Test
    void defaultsToLaxAndRequiresSecureForNone() {
        assertThat(SessionCookies.sameSite(null, false)).isEqualTo("Lax");
        assertThat(SessionCookies.sameSite("strict", true)).isEqualTo("Strict");
        assertThat(SessionCookies.sameSite("None", true)).isEqualTo("None");
        assertThatThrownBy(() -> SessionCookies.sameSite("None", false))
                .isInstanceOf(IllegalStateException.class);
    }
}
