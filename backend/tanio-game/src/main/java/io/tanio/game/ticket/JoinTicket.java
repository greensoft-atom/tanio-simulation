package io.tanio.game.ticket;

import io.tanio.game.data.Mode;
import io.tanio.game.data.Stats;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/**
 * What a join ticket says (lobby.md §4.2): who joins, where, and what the roster and the tank need. The lobby makes it, the
 * game-server reads it; {@link TicketCodec} turns it into a signed JWT and back. The node, room and single-use checks are the
 * game-server's (game-protocol.md §2).
 */
@Value
@Builder(toBuilder = true)
public class JoinTicket {

    /** A ticket is valid this long; the lobby holds the seat for the same time. */
    public static final Duration LIFETIME = Duration.ofSeconds(30);

    /** Claim jti: the ticket id, used once. */
    @NonNull String id;
    /** Claim sub. */
    long accountId;
    /** Claims iat and exp. A JWT keeps whole seconds, so the parts of a second are lost. */
    @NonNull Instant issuedAt;
    @NonNull Instant expiresAt;

    /** Claims node, room, mode: where the ticket is valid. */
    int node;
    @NonNull String roomId;
    @NonNull Mode mode;

    /** Claims nick, tag, lvl, vip, stars: the name and badges for the roster. */
    @NonNull String nickname;
    int tag;
    int level;
    int vipLevel;
    int stars;

    /** Claim bonus: feature bonus + VIP bonus per stat in percent, already cut at the cap (progression.md §4.2). */
    @NonNull Stats bonusPct;
    /** Claim cls: bit n = the class with index n is unlocked on the account. */
    long classMask;
    /** Claim look. */
    @NonNull Look look;
    /**
     * Claim items: equipment code (LEVEL_UP, MINE, CAMO_NET, SCOPE) → uses allowed in this visit, min(owned, per match)
     * (economy-and-shop.md §4.1, D143). Empty without equipment, and from a lobby older than step 3d.
     */
    @NonNull @Builder.Default Map<String, Integer> items = Collections.emptyMap();
    /**
     * Claims guild and gtag (guild.md §7, D154): the player's guild when the ticket was made, for the life results and the roster.
     * Null without a guild, and from a lobby older than step 3e. The tag stays on the tank until it leaves the room.
     */
    Long guildId;
    String guildTag;
    /**
     * Claim grole (step 4f, guild.md §4): the role in that guild, LEADER, VICE or MEMBER; null without a guild, and from a lobby
     * older than step 4f. A role this version doesn't know is kept and gives nothing.
     */
    String guildRole;

    public boolean hasClass(int classIndex) {
        return classIndex >= 0 && classIndex < 32 && (classMask & (1L << classIndex)) != 0;
    }

    /** A leader or a vice of a guild may give battle commands to its guild mates on its team (guild.md §4). */
    public boolean isGuildCommander() {
        return guildId != null && ("LEADER".equals(guildRole) || "VICE".equals(guildRole));
    }

    /** The cosmetic items in use. An empty text means the default look. */
    @Value
    public static class Look {
        @NonNull String avatar;
        @NonNull String cannonShape;
        @NonNull String skin;
    }
}
