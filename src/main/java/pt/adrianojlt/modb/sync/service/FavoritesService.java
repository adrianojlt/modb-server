package pt.adrianojlt.modb.sync.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import pt.adrianojlt.modb.common.exception.InvalidFavoriteIdException;
import pt.adrianojlt.modb.sync.dto.FavoriteRequest;
import pt.adrianojlt.modb.sync.dto.FavoritesResponse;
import pt.adrianojlt.modb.sync.entity.SyncSection;

/**
 * Changes one favorite at a time in the favorites section that the app syncs. It works on the stored JSON, so that
 * the other items keep their order, their values and the fields this server does not know.
 */
@Service
public class FavoritesService {

    private static final String ID_FIELD = "id";
    private static final String TITLE_FIELD = "title";
    private static final String YEAR_FIELD = "year";
    private static final String TYPE_FIELD = "type";
    private static final String POSTER_FIELD = "poster";
    private static final Pattern IMDB_ID_PATTERN = Pattern.compile("tt[0-9]{7,10}");

    private static final Logger log = LoggerFactory.getLogger(FavoritesService.class);

    private final SyncService syncService;
    private final ObjectMapper objectMapper;

    public FavoritesService(SyncService syncService, ObjectMapper objectMapper) {
        this.syncService = syncService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public FavoritesResponse getFavorites(Long userId) {
        return toResponse(toItems(syncService.findPayload(userId, SyncSection.FAVORITES)));
    }

    @Transactional
    public FavoritesResponse putFavorite(Long userId, String id, FavoriteRequest request) {
        validateId(id);

        ArrayNode stored = toItems(syncService.findPayloadForUpdate(userId, SyncSection.FAVORITES));
        ArrayNode updated = objectMapper.createArrayNode()
                .add(toItem(id, request))
                .addAll(withoutId(stored, id));

        syncService.writePayload(userId, SyncSection.FAVORITES, updated);

        log.info("favorite_put user_id={} title_id={}", userId, id);

        return toResponse(updated);
    }

    @Transactional
    public FavoritesResponse deleteFavorite(Long userId, String id) {
        validateId(id);

        ArrayNode stored = toItems(syncService.findPayloadForUpdate(userId, SyncSection.FAVORITES));
        ArrayNode updated = withoutId(stored, id);

        if (updated.size() == stored.size()) {
            return toResponse(stored);
        }

        syncService.writePayload(userId, SyncSection.FAVORITES, updated);

        log.info("favorite_deleted user_id={} title_id={}", userId, id);

        return toResponse(updated);
    }

    private void validateId(String id) {
        if (!IMDB_ID_PATTERN.matcher(id).matches()) {
            throw new InvalidFavoriteIdException();
        }
    }

    /** A payload that is not an array counts as an empty list, as in the app. */
    private ArrayNode toItems(Optional<JsonNode> payload) {
        return payload
                .filter(JsonNode::isArray)
                .map(ArrayNode.class::cast)
                .orElseGet(objectMapper::createArrayNode);
    }

    private ObjectNode toItem(String id, FavoriteRequest request) {
        return objectMapper.createObjectNode()
                .put(ID_FIELD, id)
                .put(TITLE_FIELD, request.title())
                .put(YEAR_FIELD, request.year())
                .put(TYPE_FIELD, request.type())
                .put(POSTER_FIELD, request.poster());
    }

    private ArrayNode withoutId(ArrayNode items, String id) {
        ArrayNode others = objectMapper.createArrayNode();

        for (JsonNode item : items) {
            if (!id.equals(item.path(ID_FIELD).textValue())) {
                others.add(item);
            }
        }

        return others;
    }

    private FavoritesResponse toResponse(ArrayNode items) {
        List<JsonNode> usableItems = new ArrayList<>();

        for (JsonNode item : items) {
            if (hasText(item, ID_FIELD) && hasText(item, TITLE_FIELD)) {
                usableItems.add(item);
            }
        }

        return new FavoritesResponse(usableItems);
    }

    private boolean hasText(JsonNode item, String field) {
        String value = item.path(field).textValue();

        return value != null && !value.isBlank();
    }
}
