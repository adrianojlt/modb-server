package pt.adrianojlt.modb.auth.dto;

public record ExchangeCodeIssueResponse(String code, long expiresIn) {
}
