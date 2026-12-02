package com.catalog.storefront;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RepeatableQueryTest {

    @Test
    void splitsRepeatedAndCommaJoinedValues() {
        assertThat(RepeatableQuery.tokens(null)).isEmpty();
        assertThat(RepeatableQuery.tokens(new String[] {"in-ear", "compact"}))
                .containsExactly("in-ear", "compact");
        assertThat(RepeatableQuery.tokens(new String[] {"in-ear,compact"}))
                .containsExactly("in-ear", "compact");
        assertThat(RepeatableQuery.tokens(new String[] {" audio ", "", "compact"}))
                .containsExactly("audio", "compact");
    }
}
