package io.tanio.lobby.social.application;

import lombok.Value;

/** The answer to a friend request: SENT with the request, or FRIENDS with the card when the other one had asked already. */
@Value
public class RequestAnswer {

    public enum Result { SENT, FRIENDS }

    Result result;
    /** SENT. */
    FriendRequestInfo request;
    /** FRIENDS. */
    CardInfo friend;

    static RequestAnswer sent(FriendRequestInfo request) {
        return new RequestAnswer(Result.SENT, request, null);
    }

    static RequestAnswer friends(CardInfo friend) {
        return new RequestAnswer(Result.FRIENDS, null, friend);
    }
}
