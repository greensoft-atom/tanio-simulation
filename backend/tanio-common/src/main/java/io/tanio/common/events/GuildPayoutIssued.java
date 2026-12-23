package io.tanio.common.events;

import lombok.Value;

/**
 * lobby → player: a guild leader paid blue gems from the treasury to a member (guild.md §3, D164, D172). One event per payout; the
 * account id is the aggregate id. player-service books it once per payout id (wallet reason GUILD_PAYOUT), also for an account that
 * left the guild or was banned since: the gems left the treasury already.
 */
@Value
public class GuildPayoutIssued {
    long payoutId;
    long guildId;
    long blue;
    /** A predefined phrase of the catalog that the leader chose; null without one. */
    Integer phraseId;
}
