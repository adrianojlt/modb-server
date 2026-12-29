package pt.adrianojlt.modb.playback.service;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public enum SubtitleLanguage {
    PT_BR("pt-br", List.of("pob", "por", "eng")),
    PT_PT("pt-pt", List.of("por", "pob", "eng")),
    ENGLISH("en", List.of("eng")),
    OFF("off", List.of());

    private final String key;
    private final List<String> codes;

    SubtitleLanguage(String key, List<String> codes) {
        this.key = key;
        this.codes = codes;
    }

    public String key() {
        return key;
    }

    public List<String> codes() {
        return codes;
    }

    public static Optional<SubtitleLanguage> findByKey(String key) {
        return Arrays.stream(values())
                .filter(language -> language.key.equals(key))
                .findFirst();
    }
}
