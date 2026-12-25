package pt.adrianojlt.modb.auth.entity;

public enum DeviceCodeStatus {
    PENDING("pending"),
    APPROVED("approved"),
    CONSUMED("consumed"),
    EXPIRED("expired");

    private final String apiValue;

    DeviceCodeStatus(String apiValue) {
        this.apiValue = apiValue;
    }

    public String apiValue() {
        return apiValue;
    }
}
