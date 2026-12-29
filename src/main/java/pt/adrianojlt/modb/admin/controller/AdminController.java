package pt.adrianojlt.modb.admin.controller;

import org.springframework.http.ResponseEntity;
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
import pt.adrianojlt.modb.admin.dto.AdminEventItem;
import pt.adrianojlt.modb.admin.dto.AdminInstallDetailResponse;
import pt.adrianojlt.modb.admin.dto.AdminInstallItem;
import pt.adrianojlt.modb.admin.dto.AdminInstallUpdateRequest;
import pt.adrianojlt.modb.admin.dto.AdminOverviewResponse;
import pt.adrianojlt.modb.admin.dto.AdminUserItem;
import pt.adrianojlt.modb.admin.dto.InstallStatus;
import pt.adrianojlt.modb.admin.dto.PagedResponse;
import pt.adrianojlt.modb.admin.service.AdminService;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/overview")
    public ResponseEntity<AdminOverviewResponse> getOverview(
            @RequestParam(defaultValue = "7") int days,
            @RequestParam(defaultValue = "true") boolean confirmedOnly) {
        return ResponseEntity.ok(adminService.getOverview(days, confirmedOnly));
    }

    @GetMapping("/events")
    public ResponseEntity<PagedResponse<AdminEventItem>> getEvents(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) String target,
            @RequestParam(required = false) String appVersion,
            @RequestParam(required = false) String deviceType,
            @RequestParam(required = false) String installId,
            @RequestParam(defaultValue = "false") boolean includeDebug,
            @RequestParam(defaultValue = "7") int days,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        PagedResponse<AdminEventItem> response = adminService.getEvents(
                eventType,
                outcome,
                target,
                appVersion,
                deviceType,
                installId,
                includeDebug,
                days,
                page,
                size);

        return ResponseEntity.ok(response);
    }

    @GetMapping("/users")
    public ResponseEntity<PagedResponse<AdminUserItem>> getUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(adminService.getUsers(page, size));
    }

    @PostMapping("/users/{userId}/approve")
    public ResponseEntity<Void> approveUser(@PathVariable Long userId) {
        adminService.approveUser(userId);

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/installs")
    public ResponseEntity<PagedResponse<AdminInstallItem>> getInstalls(
            @RequestParam(defaultValue = "all") String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(adminService.getInstalls(InstallStatus.fromValue(status), page, size));
    }

    @GetMapping("/installs/{installId}")
    public ResponseEntity<AdminInstallDetailResponse> getInstall(@PathVariable String installId) {
        return ResponseEntity.ok(adminService.getInstall(installId));
    }

    @PutMapping("/installs/{installId}")
    public ResponseEntity<AdminInstallDetailResponse> updateInstall(
            @PathVariable String installId,
            @Valid @RequestBody AdminInstallUpdateRequest request) {
        return ResponseEntity.ok(adminService.updateInstall(installId, request));
    }

    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> revokeSession(@PathVariable Long sessionId) {
        adminService.revokeSession(sessionId);

        return ResponseEntity.noContent().build();
    }
}
