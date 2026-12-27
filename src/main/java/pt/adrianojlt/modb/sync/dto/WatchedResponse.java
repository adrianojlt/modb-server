package pt.adrianojlt.modb.sync.dto;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

public record WatchedResponse(
        List<JsonNode> items) {
}
