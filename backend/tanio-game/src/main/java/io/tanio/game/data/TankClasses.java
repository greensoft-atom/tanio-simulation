package io.tanio.game.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The 31 tank classes of gamedata/classes.json and their tree (tank-classes.md §3). The file is checked when it's loaded,
 * so a service with a broken file doesn't start. Never changed after loading.
 */
public final class TankClasses {

    static final String FILE = "classes.json";
    /** The classes a player may use are sent as a 32-bit mask (game-protocol.md §5.1). */
    static final int MAX_CLASSES = 32;
    static final int MAX_TIER = 3;

    private final List<TankClass> byIndex;
    private final Map<String, TankClass> byId = new LinkedHashMap<>();
    /** The children of each class, in index order; made once, as the game-server asks for every player in every tick. */
    private final Map<String, List<TankClass>> childrenById = new LinkedHashMap<>();

    public static TankClasses load() {
        return new TankClasses(Arrays.asList(GameFiles.read(FILE, TankClass[].class)));
    }

    /** @param rows in index order, every parent before its children */
    TankClasses(List<TankClass> rows) {
        Problems problems = new Problems();
        check(rows, problems);
        problems.throwIfAny();
        byIndex = Collections.unmodifiableList(new ArrayList<>(rows));
        rows.forEach(row -> byId.put(row.getId(), row));
        for (TankClass row : rows) {
            if (row.getParent() != null) {
                childrenById.computeIfAbsent(row.getParent(), parent -> new ArrayList<>()).add(row);
            }
        }
        childrenById.replaceAll((parent, children) -> Collections.unmodifiableList(children));
    }

    /** In index order, which is also the order of the tree. */
    public List<TankClass> all() {
        return byIndex;
    }

    public Optional<TankClass> find(String id) {
        return Optional.ofNullable(byId.get(id));
    }

    /** @param index the class id of the protocol */
    public Optional<TankClass> ofIndex(int index) {
        return index >= 0 && index < byIndex.size() ? Optional.of(byIndex.get(index)) : Optional.empty();
    }

    /** Simple, the class of every new life. */
    public TankClass root() {
        return byIndex.get(0);
    }

    /** In index order; not to be changed. */
    public List<TankClass> children(TankClass parent) {
        return childrenById.getOrDefault(parent.getId(), Collections.emptyList());
    }

    private static void check(List<TankClass> rows, Problems problems) {
        problems.check(!rows.isEmpty() && rows.size() <= MAX_CLASSES, FILE, "1 to " + MAX_CLASSES + " classes, not " + rows.size());
        Map<String, TankClass> seen = new LinkedHashMap<>();
        for (int i = 0; i < rows.size(); i++) {
            TankClass row = rows.get(i);
            String where = FILE + " " + (row.getId() == null ? "#" + i : row.getId());
            problems.check(row.getIndex() == i, where, "index must be " + i + ", its position in the file");
            problems.check(row.getId() != null && !row.getId().isEmpty() && !seen.containsKey(row.getId()), where, "no id, or the id twice");
            problems.check(row.getName() != null && !row.getName().isEmpty(), where, "no name");
            TankClass parent = row.getParent() == null ? null : seen.get(row.getParent());
            boolean root = row.getTier() == 0 && row.getParent() == null && i == 0;
            boolean child = row.getTier() >= 1 && row.getTier() <= MAX_TIER && parent != null && parent.getTier() == row.getTier() - 1;
            problems.check(root || child, where, "wrong place in the tree: only the first class has tier 0 and no parent, every"
                    + " other class comes after its parent and has the parent's tier + 1 (at most " + MAX_TIER + ")");
            checkStats(row, where, problems);
            checkCannons(row, where, problems);
            if (row.getId() != null) {
                seen.putIfAbsent(row.getId(), row);
            }
        }
    }

    private static void checkStats(TankClass row, String where, Problems problems) {
        problems.check(row.getBase() != null && row.getPerPoint() != null, where, "base and perPoint are needed");
        if (row.getBase() != null && row.getPerPoint() != null) {
            for (Stat stat : Stat.values()) {
                problems.check(row.getBase().get(stat) > 0, where, "base." + stat.jsonName() + " must be more than 0");
                problems.check(row.getPerPoint().get(stat) > 0, where, "perPoint." + stat.jsonName() + " must be more than 0");
            }
        }
        problems.check(row.getRecoil() >= 0, where, "recoil can't be negative");
        problems.check(row.getFov() > 0, where, "fov must be more than 0");
        problems.check(row.getViewFactor() >= 1 && row.getViewFactor() <= 2, where, "viewFactor must be 1 to 2");
    }

    private static void checkCannons(TankClass row, String where, Problems problems) {
        List<Barrel> barrels = row.getBarrels() == null ? Collections.emptyList() : row.getBarrels();
        problems.check(!barrels.isEmpty(), where, "at least one barrel");
        for (Barrel barrel : barrels) {
            problems.check(barrel.getSize() > 0, where, "a barrel with size " + barrel.getSize());
            problems.check(Math.abs(barrel.getAngle()) <= 180, where, "a barrel angle must be −180 to 180");
        }
        if (row.getCannon() == Cannon.DRONES) {
            DroneSet drones = row.getDrones();
            problems.check(drones != null && drones.getShape() != null && drones.getCount() >= 1 && drones.getCount() <= 16, where,
                    "a drone class needs drones: count 1 to 16 and a shape");
        } else {
            problems.check(row.getCannon() == Cannon.BULLETS, where, "cannon must be BULLETS or DRONES");
            problems.check(row.getDrones() == null, where, "only a drone class has drones");
        }
    }
}
