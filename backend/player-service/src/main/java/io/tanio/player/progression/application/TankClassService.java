package io.tanio.player.progression.application;

import io.tanio.common.error.ApiException;
import io.tanio.common.gamedata.TankClass;
import io.tanio.common.gamedata.TankClasses;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.domain.PlayerTankClass;
import io.tanio.player.progression.domain.PlayerTankClassRepository;
import io.tanio.player.progression.domain.UnlockSource;
import java.time.Clock;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Which tank classes a player may use in battle (docs/backend/progression.md, section 4.3). A class can be unlocked with
 * a free choice or with gems. In both cases its parent must be unlocked first.
 */
@Service
@RequiredArgsConstructor
public class TankClassService {

    /** Simple and the 4 classes above it belong to everybody. They aren't stored. */
    private static final int HIGHEST_FREE_TIER = 1;

    private final TankClasses tree;
    private final PlayerTankClassRepository unlocks;
    private final ProfileService profiles;
    private final ProgressionService progression;
    private final Clock clock;

    public TankClassesInfo info(Long accountId) {
        return info(profiles.get(accountId));
    }

    public TankClassesInfo info(Player player) {
        Set<String> unlocked = unlocked(player);
        return new TankClassesInfo(progression.info(player).getFreeClassChoices(),
                ids(c -> unlocked.contains(c.getId())),
                ids(c -> !unlocked.contains(c.getId()) && unlocked.contains(c.getParent())));
    }

    /** The player uses one free choice. */
    @Transactional(propagation = Propagation.MANDATORY)
    public TankClassesInfo choose(Long accountId, String classId) {
        Player player = profiles.lockActive(accountId);
        check(player, Collections.singletonList(classId));
        if (progression.info(player).getFreeClassChoices() < 1) {
            throw refused("CLASS_NO_CHOICE", "No free class choice. The next one comes with a higher player level");
        }
        unlock(player, classId, UnlockSource.CHOICE);
        return info(player);
    }

    /**
     * Refuses if one of the classes can't be unlocked.
     *
     * @param classIds in the order in which they'll be unlocked: a parent may come just before its child
     */
    public void check(Player player, List<String> classIds) {
        Set<String> unlocked = unlocked(player);
        for (String id : classIds) {
            TankClass wanted = tree.find(id).orElseThrow(
                    () -> new ApiException(HttpStatus.NOT_FOUND, "CLASS_NOT_FOUND", "There's no tank class '" + id + "'"));
            if (unlocked.contains(id)) {
                throw refused("CLASS_ALREADY_UNLOCKED", wanted.getName() + " is unlocked already");
            }
            if (!unlocked.contains(wanted.getParent())) {
                throw refused("CLASS_PARENT_MISSING", wanted.getName() + " needs " + wanted.getParent() + " first");
            }
            unlocked.add(id);
        }
    }

    /** @param player locked by the caller */
    @Transactional(propagation = Propagation.MANDATORY)
    public void unlock(Player player, String classId, UnlockSource source) {
        profiles.checkLocked(player);
        check(player, Collections.singletonList(classId));
        unlocks.save(PlayerTankClass.unlock(player.getAccountId(), classId, source, clock.instant()));
    }

    /** An admin takes a class back. If it was a free choice, the player gets the choice back. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void takeBack(Player player, String classId) {
        profiles.checkLocked(player);
        PlayerTankClass unlock = unlocks.findById(new PlayerTankClass.Key(player.getAccountId(), classId))
                .orElseThrow(() -> refused("ITEM_NOT_OWNED", "The player hasn't unlocked " + classId));
        Set<String> unlocked = unlocked(player);
        List<String> children = ids(c -> classId.equals(c.getParent()) && unlocked.contains(c.getId()));
        if (!children.isEmpty()) {
            throw refused("CLASS_HAS_CHILDREN", "Take " + children + " back first");
        }
        unlocks.delete(unlock);
    }

    private Set<String> unlocked(Player player) {
        Set<String> result = new HashSet<>(ids(c -> c.getTier() <= HIGHEST_FREE_TIER));
        unlocks.findByAccountId(player.getAccountId()).forEach(u -> result.add(u.getClassCode()));
        return result;
    }

    private List<String> ids(Predicate<TankClass> which) {
        return tree.all().stream().filter(which).map(TankClass::getId).collect(Collectors.toList());
    }

    private static ApiException refused(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
