package pt.adrianojlt.modb.auth.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import pt.adrianojlt.modb.auth.dto.DeviceApproveRequest;
import pt.adrianojlt.modb.auth.dto.DeviceApproveResponse;
import pt.adrianojlt.modb.auth.dto.DeviceCodeRequest;
import pt.adrianojlt.modb.auth.dto.DeviceCodeResponse;
import pt.adrianojlt.modb.auth.dto.DevicePollRequest;
import pt.adrianojlt.modb.auth.dto.DevicePollResponse;
import pt.adrianojlt.modb.auth.security.AuthenticatedUser;
import pt.adrianojlt.modb.auth.service.DeviceCodeService;

@RestController
@RequestMapping("/api/auth/device")
public class DeviceAuthController {

    private final DeviceCodeService deviceCodeService;

    public DeviceAuthController(DeviceCodeService deviceCodeService) {
        this.deviceCodeService = deviceCodeService;
    }

    @PostMapping
    public ResponseEntity<DeviceCodeResponse> startDeviceFlow(
            @Valid @RequestBody(required = false) DeviceCodeRequest request) {
        return ResponseEntity.ok(deviceCodeService.startDeviceFlow(request));
    }

    @PostMapping("/approve")
    public ResponseEntity<DeviceApproveResponse> approveDeviceCode(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody DeviceApproveRequest request) {
        DeviceApproveResponse response = deviceCodeService.approveDeviceCode(
                principal.getUserId(),
                request.userCode());

        return ResponseEntity.ok(response);
    }

    @PostMapping("/poll")
    public ResponseEntity<DevicePollResponse> pollDeviceCode(@Valid @RequestBody DevicePollRequest request) {
        return ResponseEntity.ok(deviceCodeService.pollDeviceCode(request.deviceCode()));
    }
}
