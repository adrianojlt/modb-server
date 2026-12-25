package pt.adrianojlt.modb.common.exception;

public class InstallNotFoundException extends RuntimeException {

    public InstallNotFoundException(String installId) {
        super("Install not found: " + installId);
    }
}
