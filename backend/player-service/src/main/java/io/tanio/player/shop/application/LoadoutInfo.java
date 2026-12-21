package io.tanio.player.shop.application;

import java.util.List;
import lombok.Value;

/** What a player wears and takes into battle, read-only. Ids of item_def; empty = the standard look or an empty slot. */
@Value
public class LoadoutInfo {

    Long avatarItemId;
    Long cannonShapeItemId;
    Long skinItemId;
    /** Always 4. */
    List<Long> slotItemIds;
}
