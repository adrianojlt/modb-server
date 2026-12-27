package pt.adrianojlt.modb.sync.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pt.adrianojlt.modb.auth.security.AuthenticatedUser;
import pt.adrianojlt.modb.sync.dto.WatchedResponse;
import pt.adrianojlt.modb.sync.service.WatchedService;

@RestController
@RequestMapping("/api/watched")
public class WatchedController {

    private final WatchedService watchedService;

    public WatchedController(WatchedService watchedService) {
        this.watchedService = watchedService;
    }

    @GetMapping
    public ResponseEntity<WatchedResponse> getWatched(@AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(watchedService.getWatched(principal.getUserId()));
    }
}
