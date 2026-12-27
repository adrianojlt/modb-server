package pt.adrianojlt.modb.common.exception;

public class InvalidFavoriteIdException extends RuntimeException {

    public InvalidFavoriteIdException() {
        super("Favorite id must be an IMDb ID: tt followed by 7 to 10 digits");
    }
}
