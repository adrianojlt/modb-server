package pt.adrianojlt.modb.admin.dto;

public record DeviceBreakdownResponse(
        long tv,
        long phone,
        long unknown) {
}
