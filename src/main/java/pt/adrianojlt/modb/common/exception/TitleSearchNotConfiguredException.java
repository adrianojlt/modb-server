package pt.adrianojlt.modb.common.exception;

public class TitleSearchNotConfiguredException extends RuntimeException {

    public TitleSearchNotConfiguredException() {
        super("Title search is not configured");
    }
}
