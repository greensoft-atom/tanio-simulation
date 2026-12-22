package io.tanio.lobby.social.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.Cached;
import io.tanio.common.data.Json;
import io.tanio.common.data.Sha256;
import io.tanio.lobby.social.domain.ChatPhrase;
import io.tanio.lobby.social.domain.ChatPhraseRepository;
import io.tanio.lobby.social.domain.Emoticon;
import io.tanio.lobby.social.domain.EmoticonRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The quick-chat phrases and emotes in memory (lobby.md §9, D140). A change in the tables is seen within 60 s, the switch of an admin
 * at once. A broken row stops the start; later the old catalog stays and the log gets an ERROR (as every cached table).
 */
@Service
public class CatalogService {

    /** The languages every phrase must have. */
    static final List<String> LANGUAGES = Arrays.asList("en", "ko");
    private static final int VERSION_LENGTH = 16;

    private final ChatPhraseRepository phrases;
    private final EmoticonRepository emotes;
    private final Json json;
    private final Cached<Catalog> catalog;

    public CatalogService(ChatPhraseRepository phrases, EmoticonRepository emotes, Json json, Clock clock) {
        this.phrases = phrases;
        this.emotes = emotes;
        this.json = json;
        this.catalog = new Cached<>("chat_phrase and emoticon", clock, this::read);
    }

    public Catalog current() {
        return catalog.get();
    }

    public boolean hasPhrase(int id) {
        return current().getPhraseIds().contains(id);
    }

    public boolean hasEmote(int id) {
        return current().getEmoteIds().contains(id);
    }

    /**
     * For admins (administration.md §4.5), inside their transaction; {@link #changed} after the commit.
     *
     * @param kind phrases or emotes
     * @return false if there is no such entry
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean setEnabled(String kind, int id, boolean enabled) {
        if (kind.equals("phrases")) {
            return phrases.findById(id).map(p -> {
                p.show(enabled);
                return true;
            }).orElse(false);
        }
        return emotes.findById(id).map(e -> {
            e.show(enabled);
            return true;
        }).orElse(false);
    }

    /** The next call reads the tables again. */
    public void changed() {
        catalog.readAgain();
    }

    private Catalog read() {
        List<Catalog.Phrase> phraseList = new ArrayList<>();
        for (ChatPhrase row : phrases.findByEnabledTrueOrderBySortAscIdAsc()) {
            phraseList.add(new Catalog.Phrase(row.getId(), checked(row.getCode(), "chat_phrase " + row.getId() + ": code"),
                    texts(row)));
        }
        List<Catalog.Emote> emoteList = new ArrayList<>();
        for (Emoticon row : emotes.findByEnabledTrueOrderBySortAscIdAsc()) {
            String where = "emoticon " + row.getId();
            emoteList.add(new Catalog.Emote(row.getId(), checked(row.getCode(), where + ": code"),
                    checked(row.getSprite(), where + ": sprite")));
        }
        String version = Sha256.of(json.write(Arrays.asList(phraseList, emoteList))).substring(0, VERSION_LENGTH);
        return new Catalog(version, phraseList, emoteList);
    }

    private Map<String, String> texts(ChatPhrase row) {
        JsonNode node = json.tree(row.getText());
        Map<String, String> texts = new LinkedHashMap<>();
        for (String language : LANGUAGES) {
            String text = node == null ? null : node.path(language).asText(null);
            texts.put(language, checked(text, "chat_phrase " + row.getId() + ": text." + language));
        }
        return texts;
    }

    private static String checked(String value, String what) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException(what + " is empty");
        }
        return value;
    }
}
