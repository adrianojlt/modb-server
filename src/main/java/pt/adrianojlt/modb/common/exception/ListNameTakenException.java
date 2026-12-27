package pt.adrianojlt.modb.common.exception;

public class ListNameTakenException extends RuntimeException {

    public ListNameTakenException() {
        super("List name is already taken");
    }
}
