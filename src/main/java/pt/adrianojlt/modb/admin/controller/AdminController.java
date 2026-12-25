package pt.adrianojlt.modb.admin.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import pt.adrianojlt.modb.admin.dto.AdminEventItem;
import pt.adrianojlt.modb.admin.dto.AdminOverviewResponse;
import pt.adrianojlt.modb.admin.dto.AdminUserItem;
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
            @RequestParam(defaultValue = "7") int days) {
        return ResponseEntity.ok(adminService.getOverview(days));
    }

    @GetMapping("/events")
    public ResponseEntity<PagedResponse<AdminEventItem>> getEvents(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) String target,
            @RequestParam(required = false) String appVersion,
            @RequestParam(required = false) String deviceType,
            @RequestParam(defaultValue = "7") int days,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        PagedResponse<AdminEventItem> response = adminService.getEvents(
                eventType,
                outcome,
                target,
                appVersion,
                deviceType,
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

    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> revokeSession(@PathVariable Long sessionId) {
        adminService.revokeSession(sessionId);

        return ResponseEntity.noContent().build();
    }
}
