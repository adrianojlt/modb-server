package pt.adrianojlt.modb.sync.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;

import pt.adrianojlt.modb.sync.dto.WatchedResponse;
import pt.adrianojlt.modb.sync.entity.SyncSection;

@Service
public class WatchedService {

    private static final String MOVIES_FIELD = "movies";

    private final SyncService syncService;

    public WatchedService(SyncService syncService) {
        this.syncService = syncService;
    }

    @Transactional(readOnly = true)
    public WatchedResponse getWatched(Long userId) {
        JsonNode payload = syncService.findPayload(userId, SyncSection.WATCHED)
                .orElseGet(MissingNode::getInstance);

        return new WatchedResponse(TitleItems.usableItems(TitleItems.arrayOrEmpty(payload.path(MOVIES_FIELD))));
    }
}
