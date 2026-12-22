package io.tanio.player.progression.application;

import io.tanio.common.data.Settings;
import io.tanio.common.gamedata.Reward;
import io.tanio.common.gamedata.TankClasses;
import io.tanio.player.progression.domain.FeatureRule;
import io.tanio.player.progression.domain.LevelTable;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** The rules that the client shows. They come from the same tables as the rules that the server uses. */
@Service
public class RulesService {

    private final LevelTableCache levels;
    private final FeatureTableCache features;
    private final TankClasses tankClasses;
    private final IntSupplier bluePerGem;
    private final IntSupplier dailyCapBlue;

    public RulesService(LevelTableCache levels, FeatureTableCache features, TankClasses tankClasses, Settings settings) {
        this.levels = levels;
        this.features = features;
        this.tankClasses = tankClasses;
        this.bluePerGem = settings.number("pickup.blue-per-gem");
        this.dailyCapBlue = settings.number("pickup.daily-cap-blue");
    }

    public GameRules rules() {
        return new GameRules(levels(), features.get().all().stream().map(RulesService::feature).collect(Collectors.toList()),
                tankClasses.all().stream()
                        .map(c -> new GameRules.TankClass(c.getId(), c.getName(), c.getTier(), c.getParent(),
                                c.getTier() <= TankClassService.HIGHEST_FREE_TIER))
                        .collect(Collectors.toList()),
                new GameRules.ArenaGem(bluePerGem.getAsInt(), dailyCapBlue.getAsInt()));
    }

    private List<GameRules.Level> levels() {
        LevelTable table = levels.get();
        return table.rules().stream().map(rule -> {
            Reward gift = table.giftAt(rule.getLevel());
            return new GameRules.Level(rule.getLevel(), rule.getGrade(), table.expToNext(rule.getLevel()), rule.getFeaturePoints(),
                    rule.getClassChoices(), gift.getBlue(), gift.getRed());
        }).collect(Collectors.toList());
    }

    private static GameRules.Feature feature(FeatureRule rule) {
        return new GameRules.Feature(rule.getFeature(), rule.getLevel(), rule.getRequiredGrade(), rule.getPriceBlue(), rule.getPriceRed(),
                rule.getBonusPct());
    }
}
