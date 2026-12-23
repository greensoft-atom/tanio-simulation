package io.tanio.player.progression.application;

import io.tanio.common.data.Settings;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.domain.LevelTable;
import io.tanio.player.progression.domain.PlayerFeatureRepository;
import io.tanio.player.progression.domain.PlayerTankClassRepository;
import io.tanio.player.progression.domain.UnlockSource;
import java.util.function.IntSupplier;
import org.springframework.stereotype.Service;

/** Everything that is calculated from the player level and the upgrades (D78): it's never stored. */
@Service
public class ProgressionService {

    private static final int MAX_STARS = 5;

    private final LevelTableCache levelTable;
    private final PlayerFeatureRepository features;
    private final PlayerTankClassRepository tankClasses;
    private final IntSupplier levelsPerStar;

    public ProgressionService(LevelTableCache levelTable, PlayerFeatureRepository features, PlayerTankClassRepository tankClasses,
            Settings settings) {
        this.levelTable = levelTable;
        this.features = features;
        this.tankClasses = tankClasses;
        this.levelsPerStar = settings.number("cannon.levels-per-star");
    }

    public ProgressionInfo info(Player player) {
        Long accountId = player.getAccountId();
        int level = player.getLevel();
        LevelTable table = levelTable.get();
        int cannonLevel = (int) features.cannonLevel(accountId);
        int usedChoices = (int) tankClasses.countByAccountIdAndSource(accountId, UnlockSource.CHOICE);
        return new ProgressionInfo(
                table.gradeAt(level),
                table.expToNext(level),
                Math.max(0, table.featurePointsUpTo(level) - cannonLevel),
                Math.max(0, table.classChoicesUpTo(level) - usedChoices),
                cannonLevel,
                stars(cannonLevel));
    }

    /** The part that the client shows after getting exp. */
    public LevelInfo level(Player player) {
        ProgressionInfo info = info(player);
        return new LevelInfo(player.getLevel(), info.getGrade(), player.getExp(), info.getExpToNext(),
                info.getFreeFeaturePoints(), info.getFreeClassChoices());
    }

    /** The highest player level of the level table. */
    public int maxLevel() {
        return levelTable.get().maxLevel();
    }

    /** 0-5 stars, only for show. The setting 0 = no stars. */
    private int stars(int cannonLevel) {
        int step = levelsPerStar.getAsInt();
        return step == 0 ? 0 : Math.min(MAX_STARS, cannonLevel / step);
    }
}
