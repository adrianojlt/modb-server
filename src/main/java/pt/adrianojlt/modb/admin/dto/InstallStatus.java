package pt.adrianojlt.modb.admin.dto;

import java.util.Arrays;

import pt.adrianojlt.modb.common.exception.InvalidInstallStatusException;

public enum InstallStatus {
    ALL("all"),
    UNCONFIRMED("unconfirmed"),
    CONFIRMED("confirmed");

    private final String value;

    InstallStatus(String value) {
        this.value = value;
    }

    public static InstallStatus fromValue(String rawValue) {
        return Arrays.stream(values())
                .filter(status -> status.value.equals(rawValue))
                .findFirst()
                .orElseThrow(() -> new InvalidInstallStatusException(rawValue));
    }
}
