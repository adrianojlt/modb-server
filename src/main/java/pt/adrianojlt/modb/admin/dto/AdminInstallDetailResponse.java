package pt.adrianojlt.modb.admin.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.JsonNode;

public record AdminInstallDetailResponse(
        @JsonUnwrapped AdminInstallItem install,
        String deviceName,
        String androidId,
        String lastIp,
        String userEmail,
        JsonNode info,
        List<AdminInstallSummary> sameDevice) {
}
