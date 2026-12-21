package io.tanio.common.gamedata;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The class tree, from the file gamedata/classes.json (docs/backend/progression.md, section 2.3). All services have the
 * same file. The battle values of the classes are added when the game-server needs them.
 */
public class TankClasses {

    private final Map<String, TankClass> classes = new LinkedHashMap<>();

    public static TankClasses load() {
        try (InputStream file = TankClasses.class.getResourceAsStream("/gamedata/classes.json")) {
            return new TankClasses(Arrays.asList(new ObjectMapper().readValue(file, TankClass[].class)));
        } catch (IOException e) {
            throw new IllegalStateException("gamedata/classes.json can't be read", e);
        }
    }

    /** @param rows every parent before its children */
    TankClasses(Collection<TankClass> rows) {
        for (TankClass row : rows) {
            TankClass parent = classes.get(row.getParent());
            if (row.getTier() == 0 ? row.getParent() != null : parent == null || parent.getTier() != row.getTier() - 1) {
                throw new IllegalStateException("classes.json: " + row.getId() + " has the wrong parent " + row.getParent());
            }
            if (classes.put(row.getId(), row) != null) {
                throw new IllegalStateException("classes.json: " + row.getId() + " is there twice");
            }
        }
    }

    /** In the order of the tree. */
    public Collection<TankClass> all() {
        return Collections.unmodifiableCollection(classes.values());
    }

    public Optional<TankClass> find(String id) {
        return Optional.ofNullable(classes.get(id));
    }
}
