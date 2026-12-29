package pt.adrianojlt.modb.common.exception;

public class TitleNotFoundException extends RuntimeException {

    public TitleNotFoundException() {
        super("Title not found");
    }
}
