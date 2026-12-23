package io.tanio.game.protocol;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;

/** The message types of game-protocol.md §4 (client → server, 0x01–0x3F) and §5 (server → client, 0x40–0x7F). */
public final class MessageType {

    // client → server
    public static final int HELLO = 0x01;
    public static final int INPUT = 0x03;
    public static final int ADD_STAT = 0x04;
    public static final int CHOOSE_CLASS = 0x05;
    public static final int CHOOSE_BUFF = 0x06;
    public static final int RESPAWN = 0x07;
    public static final int LEAVE = 0x08;
    public static final int PING = 0x09;
    public static final int RESYNC = 0x0A;
    public static final int USE_ITEM = 0x10;
    public static final int QUICK_CHAT = 0x11;
    public static final int EMOTE = 0x12;
    public static final int GUILD_COMMAND = 0x13;

    // server → client: connection and room
    public static final int WELCOME = 0x40;
    public static final int REFUSED = 0x41;
    public static final int KICK = 0x42;
    public static final int TICK = 0x43;
    public static final int PONG = 0x44;
    public static final int NOTICE = 0x45;
    public static final int VIEW_RESET = 0x46;
    public static final int WALLS = 0x47;
    public static final int ROSTER_ADD = 0x48;
    public static final int ROSTER_REMOVE = 0x49;
    public static final int LEADERBOARD = 0x4A;
    public static final int TANK_DEATH = 0x4B;
    // server → client: your own tank
    public static final int SELF_MOTION = 0x50;
    public static final int SELF_STATE = 0x51;
    public static final int LIFE_START = 0x52;
    public static final int LIFE_END = 0x53;
    public static final int SELF_VOLLEY = 0x54;
    // server → client: what you see
    public static final int TANK_ENTER = 0x58;
    public static final int TANK_UPDATE = 0x59;
    public static final int TANK_LEAVE = 0x5A;
    public static final int DRONES = 0x5B;
    public static final int VOLLEY = 0x60;
    public static final int BULLET_END = 0x61;
    public static final int SHAPE_ENTER = 0x68;
    public static final int SHAPE_HEALTH = 0x69;
    public static final int SHAPE_LEAVE = 0x6A;
    public static final int GEM_ENTER = 0x6B;
    public static final int GEM_LEAVE = 0x6C;
    // server → client: what players say
    public static final int MINE_ENTER = 0x70;
    public static final int MINE_LEAVE = 0x71;
    public static final int MINE_BLAST = 0x72;
    /** match modes: the phase, the time and the score of the teams (game-modes.md §8) */
    public static final int MODE_STATE = 0x73;
    public static final int CHAT = 0x74;
    public static final int TANK_EMOTE = 0x75;
    public static final int GUILD_ORDER = 0x76;
    /** Tag: tanks that changed their team (game-modes.md §10, D176) */
    public static final int TEAM_CHANGE = 0x77;

    private static final Map<Integer, String> NAMES = new HashMap<>();

    static {
        for (Field field : MessageType.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == int.class) {
                try {
                    NAMES.put(field.getInt(null), field.getName());
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
    }

    private MessageType() {
    }

    /** For logs: "TICK", or "0x7E" for an unknown type. */
    public static String name(int type) {
        return NAMES.getOrDefault(type, String.format("0x%02X", type));
    }

    public static boolean isFromClient(int type) {
        return type < 0x40;
    }
}
