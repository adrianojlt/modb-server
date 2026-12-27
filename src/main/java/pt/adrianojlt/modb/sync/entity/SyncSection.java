package pt.adrianojlt.modb.sync.entity;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import pt.adrianojlt.modb.common.exception.InvalidSyncSectionException;

public enum SyncSection {
    FAVORITES("favorites"),
    TV_CHANNELS("tv_channels"),
    WATCH_HISTORY("watch_history"),
    PROGRESS("progress"),
    WATCHED("watched"),
    LISTS("lists"),
    SETTINGS("settings");

    private static final Map<String, SyncSection> BY_KEY = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(SyncSection::key, Function.identity()));

    private final String key;

    SyncSection(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }

    public static SyncSection fromKey(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) {
            throw new InvalidSyncSectionException("Sync section must not be blank");
        }

        SyncSection section = BY_KEY.get(rawKey);

        if (section == null) {
            throw new InvalidSyncSectionException("Unknown sync section: " + rawKey);
        }

        return section;
    }
}
