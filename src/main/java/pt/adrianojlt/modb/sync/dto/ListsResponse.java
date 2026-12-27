package pt.adrianojlt.modb.sync.dto;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

public record ListsResponse(
        List<JsonNode> watchList,
        List<UserList> lists) {

    public record UserList(
            String name,
            List<JsonNode> items) {
    }
}
