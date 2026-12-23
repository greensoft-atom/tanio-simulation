package io.tanio.lobby.guild.application;

import lombok.Value;
import org.springframework.http.HttpStatus;

/** Step 2 of a new guild (database.md §5): player-service checks name and tag and takes the fee, once per guild id. */
public interface GuildFees {

    FeeAnswer pay(long accountId, long guildId, long blue, String name, String tag);

    /** PAID, REFUSED with the error of player-service, or UNKNOWN (no answer: the gems may be taken or not; ask again later). */
    @Value
    class FeeAnswer {
        public static final FeeAnswer PAID = new FeeAnswer(Result.PAID, null, null, null);
        public static final FeeAnswer UNKNOWN = new FeeAnswer(Result.UNKNOWN, null, null, null);

        Result result;
        /** The answer of player-service for the player, if refused. */
        HttpStatus status;
        String code;
        String message;

        public static FeeAnswer refused(HttpStatus status, String code, String message) {
            return new FeeAnswer(Result.REFUSED, status, code, message);
        }

        public enum Result {
            PAID, REFUSED, UNKNOWN
        }
    }
}
