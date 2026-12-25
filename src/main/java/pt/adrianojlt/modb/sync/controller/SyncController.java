package pt.adrianojlt.modb.sync.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import pt.adrianojlt.modb.auth.security.AuthenticatedUser;
import pt.adrianojlt.modb.sync.dto.BulkSyncRequest;
import pt.adrianojlt.modb.sync.dto.BulkSyncResponse;
import pt.adrianojlt.modb.sync.dto.SyncResponse;
import pt.adrianojlt.modb.sync.dto.SyncSectionUpdateRequest;
import pt.adrianojlt.modb.sync.dto.SyncSectionUpdateResponse;
import pt.adrianojlt.modb.sync.service.SyncService;

@RestController
@RequestMapping("/api/sync")
public class SyncController {

    private final SyncService syncService;

    public SyncController(SyncService syncService) {
        this.syncService = syncService;
    }

    @GetMapping
    public ResponseEntity<SyncResponse> getSyncState(@AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(syncService.getSyncState(principal.getUserId()));
    }

    @PutMapping("/{section}")
    public ResponseEntity<SyncSectionUpdateResponse> updateSection(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable String section,
            @Valid @RequestBody SyncSectionUpdateRequest request) {
        SyncSectionUpdateResponse response = syncService.updateSection(
                principal.getUserId(),
                section,
                request);

        return ResponseEntity.ok(response);
    }

    @PutMapping
    public ResponseEntity<BulkSyncResponse> bulkUpdate(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody BulkSyncRequest request) {
        BulkSyncResponse response = syncService.bulkUpdate(principal.getUserId(), request);

        return ResponseEntity.ok(response);
    }
}
