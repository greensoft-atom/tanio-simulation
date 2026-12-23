package io.tanio.lobby.guild.application;

import java.util.List;
import lombok.Value;

/** POST /social/guild/treasury/distribute: the treasury after it, and one payout per member. */
@Value
public class PayoutAnswer {

    long blue;
    List<Payout> payouts;

    @Value
    public static class Payout {
        long payoutId;
        long accountId;
        long amount;
    }
}
