package pt.adrianojlt.modb.recommendation.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import pt.adrianojlt.modb.recommendation.dto.TitleProgress;
import pt.adrianojlt.modb.recommendation.entity.WatchStatus;

import static org.assertj.core.api.Assertions.assertThat;

class WatchActivityTest {

    private static final String MOVIE = "movie";
    private static final String SERIES = "series";
    private static final String TITLE_ID = "tt0000001";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "{\"pos\":2400,\"dur\":6000}   | 40",
            "{\"pos\":0,\"dur\":6000}      | 0",
            "{\"pos\":5999.9,\"dur\":6000} | 99",
            "{\"pos\":17.4,\"dur\":60}     | 29",
            "{\"pos\":7000,\"dur\":6000}   | 100",
            "{\"pos\":-5,\"dur\":6000}     | 0",
            "{\"pos\":2400,\"dur\":0}      | null",
            "{\"pos\":2400,\"dur\":-1}     | null",
            "{\"pos\":2400}                | null",
            "{\"dur\":6000}                | null",
            "{\"pos\":\"2400\",\"dur\":\"6000\"} | null",
            "{}                            | null"
    })
    void percentIsRoundedDownAndKeptBetweenZeroAndOneHundred(String entry, Integer expected) throws Exception {
        WatchActivity activity = activity("{\"movie:tt0000001\":" + entry + "}", "{}");

        assertThat(activity.progressOf(TITLE_ID, MOVIE)).isEqualTo(movie(WatchStatus.STARTED, expected));
    }

    @Test
    void watchedMovieIsCompleteUnlessItIsPlayingAgain() throws Exception {
        String watched = "{\"movies\":[{\"id\":\"tt0000009\"},{\"id\":\"tt0000001\"}],\"episodes\":[]}";

        assertThat(activity("{}", watched).progressOf(TITLE_ID, MOVIE))
                .isEqualTo(movie(WatchStatus.WATCHED, 100));
        assertThat(activity("{\"movie:tt0000001\":{\"pos\":1,\"dur\":4}}", watched).progressOf(TITLE_ID, MOVIE))
                .isEqualTo(movie(WatchStatus.WATCHED, 25));
    }

    @Test
    void lastEpisodeIsTheFurthestByNumberAndNotByText() throws Exception {
        WatchActivity activity = activity(
                """
                        {"tv:tt0000001:1:20": {"pos": 1, "dur": 2, "at": 9},
                         "tv:tt0000001:2:9": {"pos": 1, "dur": 2, "at": 8},
                         "tv:tt0000002:7:1": {"pos": 1, "dur": 2, "at": 7}}""",
                """
                        {"episodes": ["tv:tt0000001:2:10", "tv:tt0000001:1:1", "tv:tt0000001:1:1", "tv:tt0000002:8:1"]}""");

        assertThat(activity.progressOf(TITLE_ID, SERIES)).isEqualTo(new TitleProgress(
                WatchStatus.STARTED,
                100,
                2,
                10,
                2));
    }

    @Test
    void watchedEpisodeThatIsPlayingAgainShowsItsProgress() throws Exception {
        WatchActivity activity = activity(
                "{\"tv:tt0000001:1:2\":{\"pos\":30,\"dur\":100}}",
                "{\"episodes\":[\"tv:tt0000001:1:2\"]}");

        assertThat(activity.progressOf(TITLE_ID, SERIES)).isEqualTo(new TitleProgress(
                WatchStatus.STARTED,
                30,
                1,
                2,
                1));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "null",
            "7",
            "\"movie:tt0000001\"",
            "[\"movie:tt0000001\", \"tv:tt0000001:1:1\"]",
            "{\"movie:tt0000001\": 5, \"tv:tt0000001:1:1\": null}",
            "{\"tv:tt0000001:null:null\": {\"pos\": 1, \"dur\": 2}, \"tv:tt0000001:1\": {\"pos\": 1, \"dur\": 2}}",
            "{\"tv:tt0000001:99999999999:1\": {\"pos\": 1, \"dur\": 2}}",
            "{\"movies\": {\"a\": {\"id\": \"tt0000001\"}}, \"episodes\": {\"a\": \"tv:tt0000001:1:1\"}}",
            "{\"movies\": [\"tt0000001\", null, {\"id\": 1}], \"episodes\": [1, null, {}, \"tt0000001:1:1\"]}"
    })
    void whatDoesNotFollowTheFormatCountsAsNotStarted(String section) throws Exception {
        WatchActivity activity = activity(section, section);

        assertThat(activity.progressOf(TITLE_ID, MOVIE)).isEqualTo(movie(WatchStatus.NOT_STARTED, null));
        assertThat(activity.progressOf(TITLE_ID, SERIES)).isEqualTo(new TitleProgress(
                WatchStatus.NOT_STARTED,
                null,
                null,
                null,
                0));
    }

    private WatchActivity activity(String progress, String watched) throws JsonProcessingException {
        return new WatchActivity(objectMapper.readTree(progress), objectMapper.readTree(watched));
    }

    private static TitleProgress movie(WatchStatus status, Integer percent) {
        return new TitleProgress(
                status,
                percent,
                null,
                null,
                null);
    }
}
