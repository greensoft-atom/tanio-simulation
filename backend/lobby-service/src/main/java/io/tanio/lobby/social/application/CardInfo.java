package io.tanio.lobby.social.application;

import io.tanio.lobby.social.domain.PlayerCard;
import lombok.Value;

/** What others see of a player (lobby.md §8): in friend lists, requests, search results and pushes. */
@Value
public class CardInfo {

    long accountId;
    /** Name#0042. */
    String name;
    /** Item code; null = the standard look. */
    String avatar;
    int level;
    int vipLevel;

    /** A party member whose card isn't visible (banned meanwhile, or not arrived yet): only the id. */
    public static CardInfo unknown(long accountId) {
        return new CardInfo(accountId, "", null, 0, 0);
    }

    static CardInfo of(PlayerCard card) {
        return new CardInfo(card.getAccountId(), card.fullName(), card.getAvatar(), card.getLevel(), card.getVipLevel());
    }
}
