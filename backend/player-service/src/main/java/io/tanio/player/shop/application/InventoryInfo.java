package io.tanio.player.shop.application;

import java.util.List;
import java.util.Map;
import lombok.Value;

/** What a player owns, and how much of the limited offers is used up. Tank classes: TankClassesInfo. */
@Value
public class InventoryInfo {
    List<OwnedItem> items;
    /** Only offers with a limit per account that the player has bought: offer id → how often. */
    Map<Long, Integer> limitedOffersBought;
    /** Empty = no limit. */
    Integer expBoxesLeftToday;
}
