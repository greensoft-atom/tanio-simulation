package io.tanio.player.progression.application;

import io.tanio.common.data.Settings;
import io.tanio.player.progression.domain.LevelTable;
import io.tanio.player.progression.domain.PlayerFeatureRepository;
import io.tanio.player.progression.domain.PlayerTankClass;
import io.tanio.player.progression.domain.PlayerTankClassRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Everything that is calculated from the player level and the upgrades (D78): it's never stored. */
@Service
@RequiredArgsConstructor
public class ProgressionService {

    private static final int MAX_STARS = 5;

    private final LevelTableCache levelTable;
    private final PlayerFeatureRepository features;
    private final PlayerTankClassRepository tankClasses;
    private final Settings settings;

    public ProgressionInfo info(Long accountId, int level) {
        LevelTable table = levelTable.get();
        int cannonLevel = (int) features.cannonLevel(accountId);
        int usedChoices = (int) tankClasses.countByAccountIdAndSource(accountId, PlayerTankClass.Source.CHOICE);
        return new ProgressionInfo(
                table.gradeAt(level),
                table.expToNext(level),
                Math.max(0, table.featurePointsUpTo(level) - cannonLevel),
                Math.max(0, table.classChoicesUpTo(level) - usedChoices),
                cannonLevel,
                stars(cannonLevel));
    }

    /** 0-5 stars, only for show. The setting 0 = no stars. */
    private int stars(int cannonLevel) {
        int levelsPerStar = settings.getInt("cannon.levels-per-star");
        return levelsPerStar == 0 ? 0 : Math.min(MAX_STARS, cannonLevel / levelsPerStar);
    }
}
