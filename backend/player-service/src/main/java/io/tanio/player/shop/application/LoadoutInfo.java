package io.tanio.player.shop.application;

import java.util.List;
import lombok.Value;

/** What a player wears and takes into battle, read-only. Ids of item_def; empty = the standard look or an empty slot. */
@Value
public class LoadoutInfo {

    Long avatarId;
    Long cannonShapeId;
    Long skinId;
    /** Always 4: the equipment for the battle. */
    List<Long> slots;
}
