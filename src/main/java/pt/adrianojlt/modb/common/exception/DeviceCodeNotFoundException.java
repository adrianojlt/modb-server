package pt.adrianojlt.modb.common.exception;

public class DeviceCodeNotFoundException extends RuntimeException {

    public DeviceCodeNotFoundException() {
        super("Device code not found");
    }
}
