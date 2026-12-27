package pt.adrianojlt.modb.titles.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;

import pt.adrianojlt.modb.common.exception.PersonNotFoundException;
import pt.adrianojlt.modb.common.exception.TitleRateLimitExceededException;
import pt.adrianojlt.modb.common.exception.TitleSearchNotConfiguredException;
import pt.adrianojlt.modb.common.ratelimit.SlidingWindowRateLimiter;
import pt.adrianojlt.modb.titles.dto.ImdbIdResponse;
import pt.adrianojlt.modb.titles.dto.PersonResponse;
import pt.adrianojlt.modb.titles.dto.TitleItem;
import pt.adrianojlt.modb.titles.dto.TitleSearchResponse;

@Service
public class TitleService {

    private static final int YEAR_LENGTH = 4;
    private static final int MAX_CALLS_PER_MINUTE = 60;
    private static final String TMDB_MULTI_SEARCH = "multi";
    private static final String TMDB_DIRECTOR_JOB = "Director";
    private static final String TMDB_TYPE_FIELD = "media_type";
    private static final String TMDB_DEPARTMENT_FIELD = "known_for_department";
    private static final String IMAGE_BASE_URL = "https://image.tmdb.org/t/p/w342";

    /** News and talk shows: being there is not acting, whatever the character says. */
    private static final Set<Integer> GUEST_GENRES = Set.of(10763, 10767);

    /** Characters of who appears as themselves: interviews, galas, archive footage. */
    private static final Pattern AS_SELF =
            Pattern.compile("(self|himself|herself|themselves)\\b.*", Pattern.CASE_INSENSITIVE);

    private static final Logger log = LoggerFactory.getLogger(TitleService.class);

    private final TmdbClient tmdbClient;
    private final SlidingWindowRateLimiter rateLimiter;

    public TitleService(Clock clock, TmdbClient tmdbClient) {
        this.tmdbClient = tmdbClient;
        this.rateLimiter = new SlidingWindowRateLimiter(clock, MAX_CALLS_PER_MINUTE);
    }

    /** A {@code type} that is not a {@link TitleType} searches every type. */
    public TitleSearchResponse search(Long userId, String query, String type, int page) {
        checkCallAllowed(userId);

        List<TitleItem> items = new ArrayList<>();
        Optional<TitleType> requestedType = TitleType.findByValue(type);
        String tmdbType = requestedType.map(TitleType::tmdbName).orElse(TMDB_MULTI_SEARCH);
        JsonNode body = tmdbClient.search(tmdbType, query, page);

        for (JsonNode result : body.path("results")) {
            requestedType
                    .or(() -> TitleType.findByTmdbName(result.path(TMDB_TYPE_FIELD).textValue()))
                    .flatMap(resultType -> toItem(result, resultType))
                    .ifPresent(items::add);
        }

        return new TitleSearchResponse(items, page, body.path("total_pages").asInt());
    }

    public ImdbIdResponse findImdbId(Long userId, String type, long tmdbId) {
        checkCallAllowed(userId);

        String imdbId = TitleType.findByValue(type)
                .flatMap(titleType -> tmdbClient.findExternalIds(titleType.tmdbName(), tmdbId))
                .flatMap(body -> findText(body, "imdb_id"))
                .orElse(null);

        return new ImdbIdResponse(imdbId);
    }

    public PersonResponse getPerson(Long userId, long tmdbId) {
        checkCallAllowed(userId);

        JsonNode person = tmdbClient.findPerson(tmdbId).orElseThrow(PersonNotFoundException::new);
        JsonNode credits = person.path("combined_credits");

        return new PersonResponse(
                String.valueOf(tmdbId),
                findText(person, TitleType.PERSON.tmdbTitleField()).orElse(""),
                findText(person, TMDB_DEPARTMENT_FIELD).orElse(null),
                findImage(person, TitleType.PERSON).orElse(null),
                toTitles(credits.path("cast"), credit -> !isGuest(credit)),
                toTitles(credits.path("crew"), this::isDirector));
    }

    private void checkCallAllowed(Long userId) {
        if (!tmdbClient.isConfigured()) {
            throw new TitleSearchNotConfiguredException();
        }

        if (!rateLimiter.tryAcquire(Map.of(userId.toString(), 1))) {
            log.warn("title_search_rate_limited user_id={}", userId);
            throw new TitleRateLimitExceededException();
        }
    }

    private boolean isDirector(JsonNode credit) {
        return TMDB_DIRECTOR_JOB.equals(credit.path("job").textValue());
    }

    private boolean isGuest(JsonNode credit) {
        for (JsonNode genre : credit.path("genre_ids")) {
            if (GUEST_GENRES.contains(genre.asInt())) {
                return true;
            }
        }

        return findText(credit, "character")
                .filter(character -> AS_SELF.matcher(character.strip()).matches())
                .isPresent();
    }

    /** Movies and series of the credits, most voted first. A person can have several credits in the same title. */
    private List<TitleItem> toTitles(JsonNode credits, Predicate<JsonNode> isIncluded) {
        Comparator<JsonNode> byVotes = Comparator.comparingInt(credit -> credit.path("vote_count").asInt());

        Map<List<String>, TitleItem> titles = StreamSupport.stream(credits.spliterator(), false)
                .filter(isIncluded)
                .sorted(byVotes.reversed())
                .flatMap(credit -> toTitle(credit).stream())
                .collect(Collectors.toMap(
                        title -> List.of(title.type(), title.tmdbId()),
                        Function.identity(),
                        (mostVoted, repeated) -> mostVoted,
                        LinkedHashMap::new));

        return List.copyOf(titles.values());
    }

    /** Empty when the credit is not of a movie or series. */
    private Optional<TitleItem> toTitle(JsonNode credit) {
        return TitleType.findByTmdbName(credit.path(TMDB_TYPE_FIELD).textValue())
                .filter(type -> type != TitleType.PERSON)
                .flatMap(type -> toItem(credit, type));
    }

    /** Empty when the result has no ID or no title. */
    private Optional<TitleItem> toItem(JsonNode result, TitleType type) {
        JsonNode id = result.path("id");
        Optional<String> title = findText(result, type.tmdbTitleField());

        if (!id.isIntegralNumber() || title.isEmpty()) {
            return Optional.empty();
        }

        String date = type.findTmdbDateField().flatMap(field -> findText(result, field)).orElse("");
        String department = type == TitleType.PERSON ? findText(result, TMDB_DEPARTMENT_FIELD).orElse(null) : null;

        return Optional.of(new TitleItem(
                id.asText(),
                type.value(),
                title.get(),
                date.substring(0, Math.min(YEAR_LENGTH, date.length())),
                findImage(result, type).orElse(null),
                department));
    }

    private Optional<String> findImage(JsonNode json, TitleType type) {
        return findText(json, type.tmdbImageField()).map(IMAGE_BASE_URL::concat);
    }

    private Optional<String> findText(JsonNode json, String field) {
        return Optional.ofNullable(json.path(field).textValue())
                .filter(text -> !text.isBlank());
    }
}
