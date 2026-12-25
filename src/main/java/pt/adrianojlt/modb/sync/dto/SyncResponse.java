package pt.adrianojlt.modb.sync.dto;

import java.util.Map;

public record SyncResponse(
        Map<String, SyncSectionPayload> sections) {
}
