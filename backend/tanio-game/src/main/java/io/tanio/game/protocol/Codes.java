package io.tanio.game.protocol;

/** The numbered codes of game-protocol.md §5 and §10. The WebSocket close status follows from them. */
public final class Codes {

    private Codes() {
    }

    /** Why the server doesn't take a connection. Close status 4000 + code. */
    public enum Refuse {
        VERSION(1), TICKET_INVALID(2), TICKET_EXPIRED(3), TICKET_USED(4), WRONG_NODE(5), ROOM_CLOSED(6), SERVER_STOPPING(7);

        private final int code;

        Refuse(int code) {
            this.code = code;
        }

        public int code() {
            return code;
        }

        public int closeStatus() {
            return 4000 + code;
        }
    }

    /** Why the server ends a connection. Close status 4100 + code. What happens to the life: game-protocol.md §10. */
    public enum Kick {
        DUPLICATE(1), IDLE(2), PROTOCOL_ERROR(3), SLOW(4), ROOM_CLOSED(5), SERVER_STOP(6), ADMIN(7), BANNED(8);

        private final int code;

        Kick(int code) {
            this.code = code;
        }

        public int code() {
            return code;
        }

        public int closeStatus() {
            return 4100 + code;
        }
    }

    /** Close status after Leave. */
    public static final int CLOSE_LEAVE = 1000;

    /** TankDeath.killerKind and LifeEnd.killerKind. */
    public static final int KILLER_NONE = 0;
    public static final int KILLER_TANK = 1;
    public static final int KILLER_SHAPE = 2;
    /** An enemy base (2 Teams): no killer, no kill credit. */
    public static final int KILLER_BASE = 3;
    /** A mine: the killer is its owner, who gets the kill (economy-and-shop.md §4.1). */
    public static final int KILLER_MINE = 4;

    /** Teams (Welcome.team, RosterAdd.team): 0 = none (FFA); 2 Teams has Blue and Red, 4 Teams all four. */
    public static final int TEAM_NONE = 0;
    public static final int TEAM_BLUE = 1;
    public static final int TEAM_RED = 2;
    public static final int TEAM_GREEN = 3;
    public static final int TEAM_PURPLE = 4;

    /** QuickChat.channel and Chat.channel: everyone in the room, or the own team. */
    public static final int CHANNEL_ROOM = 0;
    public static final int CHANNEL_TEAM = 1;

    /** Equipment (game-protocol.md §3.5): the ids of gamedata/battle.json equipment.items, codes LEVEL_UP, MINE, CAMO_NET, SCOPE. */
    public static final int ITEM_LEVEL_UP = 1;
    public static final int ITEM_MINE = 2;
    public static final int ITEM_CAMOUFLAGE = 3;
    public static final int ITEM_SCOPE = 4;

    /** Notice.kind: the server stops in `seconds`. */
    public static final int NOTICE_SERVER_STOP = 1;
}
