package pt.adrianojlt.modb.common.exception;

public class StaleSyncSectionException extends RuntimeException {

    public StaleSyncSectionException(String sectionKey) {
        super("Section " + sectionKey + " has changed since the given version");
    }
}
