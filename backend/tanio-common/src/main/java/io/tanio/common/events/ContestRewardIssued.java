package io.tanio.common.events;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import lombok.Value;

/**
 * lobby → player: the reward box of a guild contest for one player who took part (liveops.md §3, guild-battles.md §6, D181). The
 * account id is the aggregate id. player-service makes the box CONTEST with the contest id as its ref, once per player and contest; a
 * reward that isn't a gift (any more) makes no box and an ERROR in its log, instead of holding back the player's other events.
 */
@Value
public class ContestRewardIssued {
    long contestId;
    /** In the format of {@link io.tanio.common.gamedata.Reward}, checked by the lobby when the contest was saved. */
    JsonNode reward;
    /** Empty: never. */
    Instant expiresAt;
}
