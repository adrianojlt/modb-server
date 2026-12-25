package pt.adrianojlt.modb.telemetry.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import pt.adrianojlt.modb.auth.security.AuthenticatedUser;
import pt.adrianojlt.modb.telemetry.dto.TelemetryBatchRequest;
import pt.adrianojlt.modb.telemetry.dto.TelemetryBatchResponse;
import pt.adrianojlt.modb.telemetry.service.TelemetryService;

@RestController
@RequestMapping("/api/events")
public class TelemetryController {

    private static final String UNKNOWN_IP = "unknown";

    private final TelemetryService telemetryService;

    public TelemetryController(TelemetryService telemetryService) {
        this.telemetryService = telemetryService;
    }

    @PostMapping
    public ResponseEntity<TelemetryBatchResponse> ingest(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody TelemetryBatchRequest request,
            HttpServletRequest httpRequest) {
        Long userId = principal != null ? principal.getUserId() : null;
        String clientIp = resolveClientIp(httpRequest);
        TelemetryBatchResponse response = telemetryService.ingest(request, userId, clientIp);

        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    private String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();

        if (remoteAddr == null || remoteAddr.isBlank()) {
            return UNKNOWN_IP;
        }

        return remoteAddr.trim();
    }
}
