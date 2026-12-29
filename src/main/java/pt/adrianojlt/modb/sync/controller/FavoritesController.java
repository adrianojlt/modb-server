package pt.adrianojlt.modb.sync.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import pt.adrianojlt.modb.auth.security.AuthenticatedUser;
import pt.adrianojlt.modb.sync.dto.FavoriteRequest;
import pt.adrianojlt.modb.sync.dto.FavoritesResponse;
import pt.adrianojlt.modb.sync.dto.TitleOrderRequest;
import pt.adrianojlt.modb.sync.service.FavoritesService;

@RestController
@RequestMapping("/api/favorites")
public class FavoritesController {

    private final FavoritesService favoritesService;

    public FavoritesController(FavoritesService favoritesService) {
        this.favoritesService = favoritesService;
    }

    @GetMapping
    public ResponseEntity<FavoritesResponse> getFavorites(@AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(favoritesService.getFavorites(principal.getUserId()));
    }

    @PutMapping("/order")
    public ResponseEntity<FavoritesResponse> orderFavorites(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody TitleOrderRequest request) {
        return ResponseEntity.ok(favoritesService.orderFavorites(principal.getUserId(), request.ids()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<FavoritesResponse> putFavorite(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable String id,
            @Valid @RequestBody FavoriteRequest request) {
        return ResponseEntity.ok(favoritesService.putFavorite(principal.getUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<FavoritesResponse> deleteFavorite(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable String id) {
        return ResponseEntity.ok(favoritesService.deleteFavorite(principal.getUserId(), id));
    }
}
