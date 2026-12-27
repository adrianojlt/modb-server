package pt.adrianojlt.modb.common.exception;

public class TitleSearchUnavailableException extends RuntimeException {

    public TitleSearchUnavailableException() {
        super("Title search is temporarily unavailable");
    }
}
