package ru.reviewstats;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;

@WebMvcTest(StatsController.class)
class StatsControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private ReviewParserClient parserClient;

    @Test
    void countsStats() throws Exception {
        when(parserClient.ratings(1)).thenReturn(List.of(
                new RatingCount(null, 2), new RatingCount(2, 1), new RatingCount(4, 1), new RatingCount(5, 2)));
        mockMvc.perform(get("/stats/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviews", is(6)))
                .andExpect(jsonPath("$.rated", is(4)))
                .andExpect(jsonPath("$.averageRating", is(4.0)))
                .andExpect(jsonPath("$.positiveShare", is(0.75)));
    }

    @Test
    void bookWithoutRatings() throws Exception {
        when(parserClient.ratings(2)).thenReturn(List.of());
        mockMvc.perform(get("/stats/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviews", is(0)))
                .andExpect(jsonPath("$.averageRating", nullValue()));
    }

    @Test
    void parserUnavailable() throws Exception {
        when(parserClient.ratings(3)).thenThrow(new ResourceAccessException("connection refused"));
        mockMvc.perform(get("/stats/3"))
                .andExpect(status().isServiceUnavailable());
    }
}
