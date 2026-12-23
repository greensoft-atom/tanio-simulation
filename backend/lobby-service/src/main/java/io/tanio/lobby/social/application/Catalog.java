package io.tanio.lobby.social.application;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.Value;

/** GET /social/catalog (lobby.md §9): the enabled phrases, emotes and guild battle commands, and a version that changes with any. */
@Getter
public class Catalog {

    private final String version;
    private final List<Phrase> phrases;
    private final List<Emote> emotes;
    /** Guild battle commands (step 4f, guild.md §4). */
    private final List<Command> commands;
    @JsonIgnore
    private final Set<Integer> phraseIds = new HashSet<>();
    @JsonIgnore
    private final Set<Integer> emoteIds = new HashSet<>();

    Catalog(String version, List<Phrase> phrases, List<Emote> emotes, List<Command> commands) {
        this.version = version;
        this.phrases = phrases;
        this.emotes = emotes;
        this.commands = commands;
        phrases.forEach(p -> phraseIds.add(p.getId()));
        emotes.forEach(e -> emoteIds.add(e.getId()));
    }

    @Value
    public static class Phrase {
        int id;
        String code;
        /** Language → text: en and ko. */
        Map<String, String> text;
    }

    @Value
    public static class Command {
        int id;
        String code;
        /** Language → text: en and ko. */
        Map<String, String> text;
        /** The client asks for a point on the map. */
        boolean needsPing;
    }

    @Value
    public static class Emote {
        int id;
        String code;
        String sprite;
    }
}
