package pt.adrianojlt.modb.sync.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import pt.adrianojlt.modb.common.exception.InvalidFavoriteIdException;
import pt.adrianojlt.modb.sync.dto.FavoriteRequest;

/**
 * Titles as the app stores them in the favorites, in the lists and in the watched movies. The changes return a new
 * array and leave the other items as they are.
 */
final class TitleItems {

    private static final String ID_FIELD = "id";
    private static final String TITLE_FIELD = "title";
    private static final String YEAR_FIELD = "year";
    private static final String TYPE_FIELD = "type";
    private static final String POSTER_FIELD = "poster";
    private static final Pattern IMDB_ID_PATTERN = Pattern.compile("tt[0-9]{7,10}");

    private TitleItems() {
    }

    static void validateId(String id) {
        if (!IMDB_ID_PATTERN.matcher(id).matches()) {
            throw new InvalidFavoriteIdException();
        }
    }

    /** Something that is not an array counts as an empty list, as in the app. */
    static ArrayNode arrayOrEmpty(JsonNode node) {
        return node instanceof ArrayNode array ? array : JsonNodeFactory.instance.arrayNode();
    }

    static ArrayNode withFirst(ArrayNode items, String id, FavoriteRequest request) {
        return JsonNodeFactory.instance.arrayNode()
                .add(toItem(id, request))
                .addAll(withoutId(items, id));
    }

    static ArrayNode withoutId(ArrayNode items, String id) {
        ArrayNode others = JsonNodeFactory.instance.arrayNode();

        for (JsonNode item : items) {
            if (!id.equals(idOf(item))) {
                others.add(item);
            }
        }

        return others;
    }

    /**
     * The usable items with one of the ids trade places among themselves, to follow the order of the ids. Everything
     * else stays in its place, such as an item that the caller did not know about.
     */
    static ArrayNode inOrder(ArrayNode items, List<String> ids) {
        Map<String, Integer> ranks = new HashMap<>();
        ArrayNode ordered = JsonNodeFactory.instance.arrayNode();

        ids.forEach(id -> ranks.putIfAbsent(id, ranks.size()));

        Iterator<JsonNode> rankedItems = usableItems(items).stream()
                .filter(item -> ranks.containsKey(idOf(item)))
                .sorted(Comparator.comparing(item -> ranks.get(idOf(item))))
                .iterator();

        for (JsonNode item : items) {
            boolean ranked = isUsable(item) && ranks.containsKey(idOf(item));
            ordered.add(ranked ? rankedItems.next() : item);
        }

        return ordered;
    }

    /** The items that can be shown: the ones with an id and a title. */
    static List<JsonNode> usableItems(ArrayNode items) {
        List<JsonNode> usableItems = new ArrayList<>();

        for (JsonNode item : items) {
            if (isUsable(item)) {
                usableItems.add(item);
            }
        }

        return usableItems;
    }

    static boolean hasText(JsonNode node, String field) {
        String value = node.path(field).textValue();

        return value != null && !value.isBlank();
    }

    private static boolean isUsable(JsonNode item) {
        return hasText(item, ID_FIELD) && hasText(item, TITLE_FIELD);
    }

    private static String idOf(JsonNode item) {
        return item.path(ID_FIELD).textValue();
    }

    private static ObjectNode toItem(String id, FavoriteRequest request) {
        return JsonNodeFactory.instance.objectNode()
                .put(ID_FIELD, id)
                .put(TITLE_FIELD, request.title())
                .put(YEAR_FIELD, request.year())
                .put(TYPE_FIELD, request.type())
                .put(POSTER_FIELD, request.poster());
    }
}
