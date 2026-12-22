package io.tanio.player.shop.application;

import lombok.Value;

/** What a player wears, as item codes for the game-server and the other players; empty = the standard look. */
@Value
public class LookCodes {
    String avatar;
    String cannonShape;
    String skin;
}
