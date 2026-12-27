package pt.adrianojlt.modb.common.exception;

public class ListNotFoundException extends RuntimeException {

    public ListNotFoundException() {
        super("List not found");
    }
}
