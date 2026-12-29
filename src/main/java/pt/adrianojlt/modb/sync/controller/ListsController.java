package pt.adrianojlt.modb.sync.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import pt.adrianojlt.modb.auth.security.AuthenticatedUser;
import pt.adrianojlt.modb.sync.dto.FavoriteRequest;
import pt.adrianojlt.modb.sync.dto.ListNameRequest;
import pt.adrianojlt.modb.sync.dto.ListsResponse;
import pt.adrianojlt.modb.sync.dto.TitleOrderRequest;
import pt.adrianojlt.modb.sync.service.ListsService;

/** The name of a list goes in the query: Spring Security refuses some of its characters in a path. */
@RestController
@RequestMapping("/api/lists")
public class ListsController {

    private final ListsService listsService;

    public ListsController(ListsService listsService) {
        this.listsService = listsService;
    }

    @GetMapping
    public ResponseEntity<ListsResponse> getLists(@AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(listsService.getLists(principal.getUserId()));
    }

    @PostMapping
    public ResponseEntity<ListsResponse> createList(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody ListNameRequest request) {
        return ResponseEntity.ok(listsService.createList(principal.getUserId(), request.name()));
    }

    @PutMapping
    public ResponseEntity<ListsResponse> renameList(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam String name,
            @Valid @RequestBody ListNameRequest request) {
        return ResponseEntity.ok(listsService.renameList(principal.getUserId(), name, request.name()));
    }

    @DeleteMapping
    public ResponseEntity<ListsResponse> deleteList(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam String name) {
        return ResponseEntity.ok(listsService.deleteList(principal.getUserId(), name));
    }

    @PutMapping("/items/order")
    public ResponseEntity<ListsResponse> orderListItems(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam String name,
            @Valid @RequestBody TitleOrderRequest request) {
        return ResponseEntity.ok(listsService.orderListItems(principal.getUserId(), name, request.ids()));
    }

    @PutMapping("/items/{id}")
    public ResponseEntity<ListsResponse> putListItem(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable String id,
            @RequestParam String name,
            @Valid @RequestBody FavoriteRequest request) {
        ListsResponse response = listsService.putListItem(
                principal.getUserId(),
                name,
                id,
                request);

        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/items/{id}")
    public ResponseEntity<ListsResponse> deleteListItem(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable String id,
            @RequestParam String name) {
        return ResponseEntity.ok(listsService.deleteListItem(principal.getUserId(), name, id));
    }

    @PutMapping("/watch-list/order")
    public ResponseEntity<ListsResponse> orderWatchListItems(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody TitleOrderRequest request) {
        return ResponseEntity.ok(listsService.orderWatchListItems(principal.getUserId(), request.ids()));
    }

    @PutMapping("/watch-list/{id}")
    public ResponseEntity<ListsResponse> putWatchListItem(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable String id,
            @Valid @RequestBody FavoriteRequest request) {
        return ResponseEntity.ok(listsService.putWatchListItem(principal.getUserId(), id, request));
    }

    @DeleteMapping("/watch-list/{id}")
    public ResponseEntity<ListsResponse> deleteWatchListItem(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable String id) {
        return ResponseEntity.ok(listsService.deleteWatchListItem(principal.getUserId(), id));
    }
}
