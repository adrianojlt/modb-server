package pt.adrianojlt.modb.auth.dto;

public record AuthProvidersResponse(boolean googleEnabled, boolean passwordEnabled) {
}
