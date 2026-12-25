package pt.adrianojlt.modb.common.exception;

public record ErrorResponse(int status, String message, String path) {
}
