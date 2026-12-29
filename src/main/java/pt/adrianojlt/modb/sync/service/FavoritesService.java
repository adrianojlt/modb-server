package pt.adrianojlt.modb.sync.service;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.MissingNode;

import pt.adrianojlt.modb.sync.dto.FavoriteRequest;
import pt.adrianojlt.modb.sync.dto.FavoritesResponse;
import pt.adrianojlt.modb.sync.entity.SyncSection;

/**
 * Changes one favorite at a time, or the order of the favorites, in the section that the app syncs. It works on the
 * stored JSON, so that the other items keep their order, their values and the fields this server does not know.
 */
@Service
public class FavoritesService {

    private static final Logger log = LoggerFactory.getLogger(FavoritesService.class);

    private final SyncService syncService;

    public FavoritesService(SyncService syncService) {
        this.syncService = syncService;
    }

    @Transactional(readOnly = true)
    public FavoritesResponse getFavorites(Long userId) {
        return toResponse(toItems(syncService.findPayload(userId, SyncSection.FAVORITES)));
    }

    @Transactional
    public FavoritesResponse putFavorite(Long userId, String id, FavoriteRequest request) {
        TitleItems.validateId(id);

        ArrayNode stored = toItems(syncService.findPayloadForUpdate(userId, SyncSection.FAVORITES));
        ArrayNode updated = TitleItems.withFirst(stored, id, request);

        syncService.writePayload(userId, SyncSection.FAVORITES, updated);

        log.info("favorite_put user_id={} title_id={}", userId, id);

        return toResponse(updated);
    }

    @Transactional
    public FavoritesResponse deleteFavorite(Long userId, String id) {
        TitleItems.validateId(id);

        ArrayNode stored = toItems(syncService.findPayloadForUpdate(userId, SyncSection.FAVORITES));
        ArrayNode updated = TitleItems.withoutId(stored, id);

        if (updated.size() == stored.size()) {
            return toResponse(stored);
        }

        syncService.writePayload(userId, SyncSection.FAVORITES, updated);

        log.info("favorite_deleted user_id={} title_id={}", userId, id);

        return toResponse(updated);
    }

    @Transactional
    public FavoritesResponse orderFavorites(Long userId, List<String> ids) {
        ArrayNode stored = toItems(syncService.findPayloadForUpdate(userId, SyncSection.FAVORITES));
        ArrayNode updated = TitleItems.inOrder(stored, ids);

        if (updated.equals(stored)) {
            return toResponse(stored);
        }

        syncService.writePayload(userId, SyncSection.FAVORITES, updated);

        log.info("favorites_ordered user_id={}", userId);

        return toResponse(updated);
    }

    private ArrayNode toItems(Optional<JsonNode> payload) {
        return TitleItems.arrayOrEmpty(payload.orElseGet(MissingNode::getInstance));
    }

    private FavoritesResponse toResponse(ArrayNode items) {
        return new FavoritesResponse(TitleItems.usableItems(items));
    }
}
