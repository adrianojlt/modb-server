package pt.adrianojlt.modb.common.exception;

public class TitleRateLimitExceededException extends RuntimeException {

    public TitleRateLimitExceededException() {
        super("Title search rate limit exceeded");
    }
}
