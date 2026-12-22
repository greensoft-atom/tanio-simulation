package io.tanio.lobby.social.application;

import java.util.List;
import lombok.Value;

/** The open requests of a player, newest first. */
@Value
public class FriendRequests {
    List<FriendRequestInfo> incoming;
    List<FriendRequestInfo> outgoing;
}
