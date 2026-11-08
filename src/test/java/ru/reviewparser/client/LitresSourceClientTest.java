package ru.reviewparser.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LitresSourceClientTest {

    @Test
    void extractsDecodedCursorFromNextPage() {
        String nextPage = "/api/arts/125226/reviews?limit=2&after=Pmk6MTE4fmk6MTM0Njg2OA%3D%3D";
        assertThat(LitresSourceClient.extractCursor(nextPage)).isEqualTo("Pmk6MTE4fmk6MTM0Njg2OA==");
    }

    @Test
    void acceptsUnencodedCursor() {
        assertThat(LitresSourceClient.extractCursor("/api/arts/1/reviews?limit=50&after=NTA=")).isEqualTo("NTA=");
    }

    @Test
    void returnsNullWhenNoNextPage() {
        assertThat(LitresSourceClient.extractCursor(null)).isNull();
        assertThat(LitresSourceClient.extractCursor("")).isNull();
    }
}
