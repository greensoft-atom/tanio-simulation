package io.tanio.lobby.live.application;

/** For tests in other packages: members join their guild's squad and get ready, as their phones would. */
public final class SquadsInTests {

    private SquadsInTests() {
    }

    public static void joinReady(SquadBook book, long guildId, long... accounts) {
        for (long account : accounts) {
            book.join(guildId, account);
            book.ready(account, true);
        }
    }
}
