package pt.adrianojlt.modb.common.exception;

public class InvalidInstallStatusException extends RuntimeException {

    public InvalidInstallStatusException(String rawValue) {
        super("Invalid install status: " + rawValue);
    }
}
