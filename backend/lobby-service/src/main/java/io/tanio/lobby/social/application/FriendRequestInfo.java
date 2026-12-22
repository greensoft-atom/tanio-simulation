package io.tanio.lobby.social.application;

import java.time.Instant;
import lombok.Value;

/** An open friend request: the card is the one of the other player (the sender for the receiver, the receiver for the sender). */
@Value
public class FriendRequestInfo {
    long id;
    CardInfo card;
    Instant createdAt;
}
