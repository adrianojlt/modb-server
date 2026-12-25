package pt.adrianojlt.modb.common.exception;

public class AuthSessionNotFoundException extends RuntimeException {

    public AuthSessionNotFoundException(Long sessionId) {
        super("Session not found: " + sessionId);
    }
}
