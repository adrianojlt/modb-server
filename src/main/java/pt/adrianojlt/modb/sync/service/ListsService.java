package pt.adrianojlt.modb.sync.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import pt.adrianojlt.modb.common.exception.ListNameTakenException;
import pt.adrianojlt.modb.common.exception.ListNotFoundException;
import pt.adrianojlt.modb.sync.dto.FavoriteRequest;
import pt.adrianojlt.modb.sync.dto.ListsResponse;
import pt.adrianojlt.modb.sync.entity.SyncSection;

/**
 * Makes one change at a time in the lists section that the app syncs. It works on the stored JSON, so that
 * everything else keeps its order, its values and the fields this server does not know.
 */
@Service
public class ListsService {

    private static final String NAME_FIELD = "name";
    private static final String ITEMS_FIELD = "items";
    private static final String LISTS_FIELD = "lists";
    private static final String WATCH_LIST_FIELD = "watch_list";

    private static final Logger log = LoggerFactory.getLogger(ListsService.class);

    private final SyncService syncService;

    public ListsService(SyncService syncService) {
        this.syncService = syncService;
    }

    @Transactional(readOnly = true)
    public ListsResponse getLists(Long userId) {
        return toResponse(toContent(syncService.findPayload(userId, SyncSection.LISTS)));
    }

    @Transactional
    public ListsResponse createList(Long userId, String rawName) {
        String name = ListNames.clean(rawName);

        return update(userId, content -> {
            requireFreeName(content, name, null);

            content.withArray(LISTS_FIELD)
                    .addObject()
                    .put(NAME_FIELD, name)
                    .putArray(ITEMS_FIELD);
        });
    }

    @Transactional
    public ListsResponse renameList(Long userId, String name, String rawNewName) {
        String newName = ListNames.clean(rawNewName);

        return update(userId, content -> {
            List<ObjectNode> renamed = requireLists(content, name);

            if (newName.equals(name)) {
                return;
            }

            requireFreeName(content, newName, name);
            renamed.forEach(list -> list.put(NAME_FIELD, newName));
        });
    }

    @Transactional
    public ListsResponse deleteList(Long userId, String name) {
        return update(userId, content -> {
            List<ObjectNode> deleted = requireLists(content, name);
            ArrayNode others = JsonNodeFactory.instance.arrayNode();

            for (JsonNode list : content.withArray(LISTS_FIELD)) {
                if (!deleted.contains(list)) {
                    others.add(list);
                }
            }

            content.set(LISTS_FIELD, others);
        });
    }

    @Transactional
    public ListsResponse putListItem(
            Long userId,
            String name,
            String id,
            FavoriteRequest request) {
        TitleItems.validateId(id);

        return update(userId, content -> requireLists(content, name)
                .forEach(list -> putItem(list, ITEMS_FIELD, id, request)));
    }

    @Transactional
    public ListsResponse deleteListItem(Long userId, String name, String id) {
        TitleItems.validateId(id);

        return update(userId, content -> requireLists(content, name)
                .forEach(list -> deleteItem(list, ITEMS_FIELD, id)));
    }

    @Transactional
    public ListsResponse putWatchListItem(Long userId, String id, FavoriteRequest request) {
        TitleItems.validateId(id);

        return update(userId, content -> putItem(content, WATCH_LIST_FIELD, id, request));
    }

    @Transactional
    public ListsResponse deleteWatchListItem(Long userId, String id) {
        TitleItems.validateId(id);

        return update(userId, content -> deleteItem(content, WATCH_LIST_FIELD, id));
    }

    @Transactional
    public ListsResponse orderListItems(Long userId, String name, List<String> ids) {
        return update(userId, content -> requireLists(content, name)
                .forEach(list -> orderItems(list, ITEMS_FIELD, ids)));
    }

    @Transactional
    public ListsResponse orderWatchListItems(Long userId, List<String> ids) {
        return update(userId, content -> orderItems(content, WATCH_LIST_FIELD, ids));
    }

    /** Writes the section only when the change made a difference. */
    private ListsResponse update(Long userId, Consumer<ObjectNode> change) {
        ObjectNode content = toContent(syncService.findPayloadForUpdate(userId, SyncSection.LISTS));
        ObjectNode before = content.deepCopy();

        change.accept(content);

        if (!content.equals(before)) {
            syncService.writePayload(userId, SyncSection.LISTS, content);

            log.info("lists_updated user_id={}", userId);
        }

        return toResponse(content);
    }

    /** The stored object, always with both arrays. What is missing or has another type counts as empty. */
    private ObjectNode toContent(Optional<JsonNode> payload) {
        ObjectNode content = payload
                .filter(JsonNode::isObject)
                .map(ObjectNode.class::cast)
                .orElseGet(JsonNodeFactory.instance::objectNode);

        content.set(WATCH_LIST_FIELD, TitleItems.arrayOrEmpty(content.path(WATCH_LIST_FIELD)));
        content.set(LISTS_FIELD, TitleItems.arrayOrEmpty(content.path(LISTS_FIELD)));

        return content;
    }

    /** The lists with a usable name. The others cannot be shown nor changed. */
    private List<ObjectNode> usableLists(ObjectNode content) {
        List<ObjectNode> usableLists = new ArrayList<>();

        for (JsonNode list : content.path(LISTS_FIELD)) {
            if (TitleItems.hasText(list, NAME_FIELD)) {
                usableLists.add((ObjectNode) list);
            }
        }

        return usableLists;
    }

    /** Nothing stops the app from sending two lists with the same name. It changes both, and so does this. */
    private List<ObjectNode> requireLists(ObjectNode content, String name) {
        List<ObjectNode> lists = usableLists(content).stream()
                .filter(list -> nameOf(list).equals(name))
                .toList();

        if (lists.isEmpty()) {
            throw new ListNotFoundException();
        }

        return lists;
    }

    /** The list being renamed, if any, does not count, so that it can change only the case of its name. */
    private void requireFreeName(ObjectNode content, String newName, String renaming) {
        String newKey = ListNames.key(newName);
        boolean usedByAnotherList = usableLists(content).stream()
                .map(this::nameOf)
                .filter(name -> !name.equals(renaming))
                .anyMatch(name -> ListNames.key(name).equals(newKey));

        if (usedByAnotherList || ListNames.isReserved(newName)) {
            throw new ListNameTakenException();
        }
    }

    private void putItem(
            ObjectNode owner,
            String field,
            String id,
            FavoriteRequest request) {
        owner.set(field, TitleItems.withFirst(TitleItems.arrayOrEmpty(owner.path(field)), id, request));
    }

    private void deleteItem(ObjectNode owner, String field, String id) {
        ArrayNode stored = TitleItems.arrayOrEmpty(owner.path(field));
        ArrayNode others = TitleItems.withoutId(stored, id);

        if (others.size() < stored.size()) {
            owner.set(field, others);
        }
    }

    private void orderItems(ObjectNode owner, String field, List<String> ids) {
        ArrayNode stored = TitleItems.arrayOrEmpty(owner.path(field));
        ArrayNode ordered = TitleItems.inOrder(stored, ids);

        if (!ordered.equals(stored)) {
            owner.set(field, ordered);
        }
    }

    private ListsResponse toResponse(ObjectNode content) {
        List<ListsResponse.UserList> lists = usableLists(content).stream()
                .map(list -> new ListsResponse.UserList(nameOf(list), usableItems(list, ITEMS_FIELD)))
                .toList();

        return new ListsResponse(usableItems(content, WATCH_LIST_FIELD), lists);
    }

    private List<JsonNode> usableItems(ObjectNode owner, String field) {
        return TitleItems.usableItems(TitleItems.arrayOrEmpty(owner.path(field)));
    }

    private String nameOf(ObjectNode list) {
        return list.path(NAME_FIELD).textValue();
    }
}
