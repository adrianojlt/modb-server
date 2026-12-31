package pt.adrianojlt.modb.common.exception;

public class RecommendationNotFoundException extends RuntimeException {

    public RecommendationNotFoundException() {
        super("Recommendation not found");
    }
}
