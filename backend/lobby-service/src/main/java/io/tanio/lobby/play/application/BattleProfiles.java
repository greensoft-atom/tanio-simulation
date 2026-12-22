package io.tanio.lobby.play.application;

/** player-service: the battle profile of a player. */
public interface BattleProfiles {

    /**
     * Creates the player if it doesn't exist yet.
     *
     * @throws io.tanio.common.error.ApiException 403 AUTH_BANNED for a banned or deleted account, 503 PLAY_UNAVAILABLE when
     *         player-service doesn't answer
     */
    BattleProfile get(long accountId);
}
