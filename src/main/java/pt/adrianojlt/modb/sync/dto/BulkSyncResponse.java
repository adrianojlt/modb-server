package pt.adrianojlt.modb.sync.dto;

import java.util.Map;

public record BulkSyncResponse(
        Map<String, Long> sections) {
}
