package io.tanio.lobby;

import io.tanio.common.error.ApiException;
import io.tanio.lobby.play.application.BattleProfile;
import io.tanio.lobby.play.application.BattleProfiles;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;

/** player-service in memory: every account is a level-31 player, unless a test says otherwise. */
@Primary
@TestComponent
public class FakeProfiles implements BattleProfiles {

    public static final List<Double> BONUS = Arrays.asList(6.0, 0.0, 2.0, 4.0, 6.0, 4.0, 2.0, 0.0);

    public final Set<Long> banned = ConcurrentHashMap.newKeySet();
    /** Accounts whose profile has 7 bonus values, as a bug of player-service would send. */
    public final Set<Long> broken = ConcurrentHashMap.newKeySet();
    public final Map<Long, Integer> levels = new ConcurrentHashMap<>();
    /** Equipment of the slots; none = a player-service before step 3d. */
    public final Map<Long, Map<String, Integer>> equipment = new ConcurrentHashMap<>();
    public final List<Long> asked = new CopyOnWriteArrayList<>();
    public volatile boolean down;

    public void reset() {
        banned.clear();
        broken.clear();
        levels.clear();
        equipment.clear();
        asked.clear();
        down = false;
    }

    @Override
    public BattleProfile get(long accountId) {
        asked.add(accountId);
        if (down) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PLAY_UNAVAILABLE", "player-service is down (test)");
        }
        if (banned.contains(accountId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "AUTH_BANNED", "This account is banned");
        }
        return new BattleProfile(accountId, "Hero" + accountId, 1234, levels.getOrDefault(accountId, 31), 1, 2,
                broken.contains(accountId) ? BONUS.subList(0, 7) : BONUS,
                Arrays.asList("SimpleCanon", "DoubleCanon", "TripleCanon", "NoSuchClass"),
                new BattleProfile.Look("", "", "SKIN_Tiger"), 17, equipment.get(accountId));
    }
}
