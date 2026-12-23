package io.tanio.game.protocol;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.Value;
import lombok.With;

/** Server messages about the connection and the room (game-protocol.md §5.1). */
public final class RoomMessages {

    private RoomMessages() {
    }

    /** The answer to Hello. The same packet has the full state (game-protocol.md §7). */
    @Value
    public static class Welcome implements ServerMessage {
        int protocolVersion;
        int tickRate;
        long tick;
        /** Mode.id() */
        int mode;
        int mapHalfSize;
        String roomId;
        int yourTankId;
        /** How long a tank waits after a lost connection. */
        int graceSeconds;
        long gameDataVersion;
        /** Bit n = class n is unlocked on the account. */
        long unlockedClasses;
        /** Codes.TEAM_*: 0 in modes without teams. */
        int team;
        /** The bases of the teams; empty in modes without teams. */
        List<Base> bases;

        static Welcome read(PacketReader r) {
            int protocolVersion = r.u16();
            int tickRate = r.u8();
            long tick = r.u32();
            int mode = r.u8();
            int mapHalfSize = r.u16();
            String roomId = r.str(Protocol.MAX_TEXT);
            int yourTankId = r.u8();
            int graceSeconds = r.u8();
            long gameDataVersion = r.u32();
            long unlockedClasses = r.u32();
            int team = r.u8();
            int n = r.u8();
            List<Base> bases = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                bases.add(new Base(r.u8(), r.i16(), r.i16(), r.i16(), r.i16()));
            }
            return new Welcome(protocolVersion, tickRate, tick, mode, mapHalfSize, roomId, yourTankId, graceSeconds, gameDataVersion,
                    unlockedClasses, team, bases);
        }

        /** A base: a rectangle from (minX, minZ) to (maxX, maxZ), as pos (1/64 u). */
        @Value
        public static class Base {
            int team;
            int minX;
            int minZ;
            int maxX;
            int maxZ;
        }

        @Override
        public int type() {
            return MessageType.WELCOME;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u16(protocolVersion).u8(tickRate).u32(tick).u8(mode).u16(mapHalfSize).str(roomId).u8(yourTankId)
                    .u8(graceSeconds).u32(gameDataVersion).u32(unlockedClasses).u8(team).u8(bases.size());
            for (Base base : bases) {
                w.u8(base.team).i16(base.minX).i16(base.minZ).i16(base.maxX).i16(base.maxZ);
            }
            w.end();
        }
    }

    /**
     * Maze (game-modes.md §11, D177): the walls of the map, in the Welcome packet right after the Welcome. A grid of cols × rows
     * square cells of cellSize u over the whole map; cell i = row × cols + col, the rows from the top of the map (+z) down, each
     * from the left (−x); bit i % 8 of byte i / 8 is 1 for a wall.
     */
    @Value
    public static class Walls implements ServerMessage {
        int cellSize;
        int cols;
        int rows;
        byte[] bits;

        static Walls read(PacketReader r) {
            int cellSize = r.u8();
            int cols = r.u8();
            int rows = r.u8();
            return new Walls(cellSize, cols, rows, r.bytes(bytes(cols, rows)));
        }

        /** The walls of a grid: wall[row][col]. */
        public static Walls of(int cellSize, boolean[][] wall) {
            int rows = wall.length;
            int cols = rows == 0 ? 0 : wall[0].length;
            byte[] bits = new byte[bytes(cols, rows)];
            for (int row = 0; row < rows; row++) {
                for (int col = 0; col < cols; col++) {
                    if (wall[row][col]) {
                        int i = row * cols + col;
                        bits[i / 8] |= (byte) (1 << (i % 8));
                    }
                }
            }
            return new Walls(cellSize, cols, rows, bits);
        }

        private static int bytes(int cols, int rows) {
            return (cols * rows + 7) / 8;
        }

        public boolean isWall(int col, int row) {
            int i = row * cols + col;
            return (bits[i / 8] >> (i % 8) & 1) != 0;
        }

        @Override
        public int type() {
            return MessageType.WALLS;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(cellSize).u8(cols).u8(rows).bytes(bits).end();
        }
    }

    /** The server doesn't take the connection; it closes with 4000 + code. */
    @Value
    public static class Refused implements ServerMessage {
        /** Codes.Refuse */
        int code;
        String text;

        @Override
        public int type() {
            return MessageType.REFUSED;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(code).str(text).end();
        }
    }

    /** The server ends the connection; it closes with 4100 + reason. */
    @Value
    public static class Kick implements ServerMessage {
        /** Codes.Kick */
        int reason;
        String text;

        @Override
        public int type() {
            return MessageType.KICK;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(reason).str(text).end();
        }
    }

    /** First message of every tick packet. */
    @Value
    public static class Tick implements ServerMessage {
        long tick;
        /** The last Input of this connection used for your tank; 65,535 before the first one. */
        int ackSeq;

        public static void write(PacketWriter w, long tick, int ackSeq) {
            w.begin(MessageType.TICK).u32(tick).u16(ackSeq).end();
        }

        @Override
        public int type() {
            return MessageType.TICK;
        }

        @Override
        public void write(PacketWriter w) {
            write(w, tick, ackSeq);
        }
    }

    @Value
    public static class Pong implements ServerMessage {
        long clientTime;

        public static void write(PacketWriter w, long clientTime) {
            w.begin(MessageType.PONG).u32(clientTime).end();
        }

        @Override
        public int type() {
            return MessageType.PONG;
        }

        @Override
        public void write(PacketWriter w) {
            write(w, clientTime);
        }
    }

    /** Kind 1: the server stops in `seconds`. The client shows its own text. */
    @Value
    public static class Notice implements ServerMessage {
        int kind;
        int seconds;

        @Override
        public int type() {
            return MessageType.NOTICE;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(kind).u16(seconds).end();
        }
    }

    /** Forget all tanks, shapes, gems, bullets and drones of the view; the full view follows. */
    @Value
    public static class ViewReset implements ServerMessage {
        @Override
        public int type() {
            return MessageType.VIEW_RESET;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).end();
        }
    }

    /** Tanks that joined the room: everyone gets them, because the leaderboard shows tanks out of view. */
    @Value
    public static class RosterAdd implements ServerMessage {
        List<RosterEntry> tanks;

        static RosterAdd read(PacketReader r) {
            int n = r.count();
            List<RosterEntry> tanks = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                int outer = r.beginItem();
                RosterEntry entry = new RosterEntry(r.u8(), r.u32(), r.str(Protocol.MAX_TEXT), r.u16(), r.u8(), r.u8(), r.u8(),
                        r.str(Protocol.MAX_TEXT), r.str(Protocol.MAX_TEXT), r.str(Protocol.MAX_TEXT), "");
                if (r.remaining() > 0) { // from step 3e: the guild tag
                    entry = entry.withGuildTag(r.str(Protocol.MAX_TEXT));
                }
                tanks.add(entry);
                r.endItem(outer);
            }
            return new RosterAdd(Collections.unmodifiableList(tanks));
        }

        @Override
        public int type() {
            return MessageType.ROSTER_ADD;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type());
            w.beginList();
            for (RosterEntry tank : tanks) {
                w.beginItem();
                w.u8(tank.tankId).u32(tank.accountId).str(tank.nickname).u16(tank.tag).u8(tank.flags).u8(tank.team).u8(tank.stars)
                        .str(tank.avatar).str(tank.cannonShape).str(tank.skin).str(tank.guildTag);
                w.endItem();
            }
            Lists.end(w, tanks.size());
        }
    }

    @Value
    public static class RosterEntry {
        public static final int FLAG_BOT = 1;
        /** a dominator of Domination (game-modes.md §8): a tank of the room, with the bot flag too; its team is in ModeState */
        public static final int FLAG_DOMINATOR = 2;

        int tankId;
        /** 0 for a bot */
        long accountId;
        String nickname;
        int tag;
        int flags;
        /** 0 = no team */
        int team;
        int stars;
        /** Item codes; empty = the standard look. */
        String avatar;
        String cannonShape;
        String skin;
        /** The tag of the player's guild, shown as [TAG]; empty without a guild and for bots (step 3e, D154). */
        @With String guildTag;
    }

    /** Tanks that left the room. Always the last message of a packet. */
    @Value
    public static class RosterRemove implements ServerMessage {
        List<Integer> tankIds;

        @Override
        public int type() {
            return MessageType.ROSTER_REMOVE;
        }

        @Override
        public void write(PacketWriter w) {
            Lists.writeU8s(w, type(), tankIds);
        }
    }

    /** The top 10 of the room and your own place, once per second. */
    @Value
    public static class Leaderboard implements ServerMessage {
        List<LeaderboardRow> rows;
        /** 0 = dead */
        int myRank;
        long myScore;

        static Leaderboard read(PacketReader r) {
            int n = r.u8();
            List<LeaderboardRow> rows = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                rows.add(new LeaderboardRow(r.u8(), r.vu()));
            }
            return new Leaderboard(Collections.unmodifiableList(rows), r.u8(), r.vu());
        }

        @Override
        public int type() {
            return MessageType.LEADERBOARD;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(rows.size());
            for (LeaderboardRow row : rows) {
                w.u8(row.tankId).vu(row.score);
            }
            w.u8(myRank).vu(myScore).end();
        }
    }

    @Value
    public static class LeaderboardRow {
        int tankId;
        long score;
    }

    /** For the kill feed, to everyone in the room. */
    @Value
    public static class TankDeath implements ServerMessage {
        int victimId;
        /** Codes.KILLER_NONE, KILLER_TANK, KILLER_SHAPE */
        int killerKind;
        int killerTankId;

        public static void write(PacketWriter w, int victimId, int killerKind, int killerTankId) {
            w.begin(MessageType.TANK_DEATH).u8(victimId).u8(killerKind).u8(killerTankId).end();
        }

        @Override
        public int type() {
            return MessageType.TANK_DEATH;
        }

        @Override
        public void write(PacketWriter w) {
            write(w, victimId, killerKind, killerTankId);
        }
    }

    /** A quick-chat phrase of a tank (game-protocol.md §5.1): to the room, or only to its team. */
    @Value
    public static class Chat implements ServerMessage {
        int tankId;
        /** Codes.CHANNEL_ROOM or CHANNEL_TEAM */
        int channel;
        int phraseId;

        static Chat read(PacketReader r) {
            return new Chat(r.u8(), r.u8(), r.u16());
        }

        @Override
        public int type() {
            return MessageType.CHAT;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(tankId).u8(channel).u16(phraseId).end();
        }
    }

    /**
     * The state of a match room (game-modes.md §8, D163, D171), to everyone in the room, after the roster: in the Welcome packet and
     * in every tick in which it changed (so every second while a clock runs). Endless modes never send it.
     */
    @Value
    public static class ModeState implements ServerMessage {
        public static final int WAITING = 0;
        public static final int RUNNING = 1;
        public static final int INTERMISSION = 2;
        /** a guild match before its start (D174): nothing takes damage */
        public static final int WARMUP = 3;
        /** a tie at the time limit (D174): the next lead wins */
        public static final int OVERTIME = 4;

        /**
         * WAITING (free play until every team has minHumans humans), RUNNING, INTERMISSION (in a guild match the end screen, then the
         * room closes), WARMUP or OVERTIME
         */
        int phase;
        /** RUNNING: to the time limit; OVERTIME: to its end; WARMUP: to the start; INTERMISSION: to the next match; WAITING: 0 */
        int secondsLeft;
        int minHumans;
        /** the winner of the last match (shown in the intermission); 0 for a draw, no winner or no match yet */
        int lastWinner;
        List<TeamState> teams;
        /**
         * the dominators of Domination, the centre of Guild Clash and those of Guild War by DOMINATION (D183), and the team that
         * holds each (0 = neutral); empty in other modes
         */
        List<DominatorState> dominators;
        /**
         * the score that wins the match: the kills of a side in Guild War by KILLS, the points in Guild Clash; 0 where no score does
         * (Domination, Guild War by DOMINATION)
         */
        int goal;

        static ModeState read(PacketReader r) {
            int phase = r.u8();
            int secondsLeft = r.u16();
            int minHumans = r.u8();
            int lastWinner = r.u8();
            int n = r.u8();
            List<TeamState> teams = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                teams.add(new TeamState(r.u8(), r.u8(), r.u16()));
            }
            int m = r.u8();
            List<DominatorState> dominators = new ArrayList<>(m);
            for (int i = 0; i < m; i++) {
                dominators.add(new DominatorState(r.u8(), r.u8()));
            }
            int goal = r.u16();
            return new ModeState(phase, secondsLeft, minHumans, lastWinner, Collections.unmodifiableList(teams),
                    Collections.unmodifiableList(dominators), goal);
        }

        @Override
        public int type() {
            return MessageType.MODE_STATE;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(phase).u16(secondsLeft).u8(minHumans).u8(lastWinner).u8(teams.size());
            for (TeamState team : teams) {
                w.u8(team.team).u8(team.humans).u16(team.score);
            }
            w.u8(dominators.size());
            for (DominatorState d : dominators) {
                w.u8(d.tankId).u8(d.team);
            }
            w.u16(goal).end();
        }
    }

    @Value
    public static class TeamState {
        int team;
        /** connected humans of the team */
        int humans;
        /** the score of the mode: in Domination the dominators the team holds */
        int score;
    }

    @Value
    public static class DominatorState {
        int tankId;
        int team;
    }

    /** An emote above a tank, to everyone in the room. */
    @Value
    public static class TankEmote implements ServerMessage {
        int tankId;
        int emoteId;

        static TankEmote read(PacketReader r) {
            return new TankEmote(r.u8(), r.u16());
        }

        @Override
        public int type() {
            return MessageType.TANK_EMOTE;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(tankId).u16(emoteId).end();
        }
    }

    /**
     * A battle command of a guild leader or vice (guild.md §4, D173), to the members of the sender's guild on its team, the sender
     * too. Flag bit 0: x and z are a point on the map.
     */
    @Value
    public static class GuildOrder implements ServerMessage {
        int tankId;
        int commandId;
        int flags;
        /** pos, in 1/64 u */
        int x;
        int z;

        static GuildOrder read(PacketReader r) {
            return new GuildOrder(r.u8(), r.u8(), r.u8(), r.i16(), r.i16());
        }

        @Override
        public int type() {
            return MessageType.GUILD_ORDER;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(tankId).u8(commandId).u8(flags).i16(x).i16(z).end();
        }
    }

    /**
     * Tag (game-modes.md §10, D176): tanks that are on another team now (a tagged tank, or the teams dealt again for the next match),
     * the own tank too. To everyone in the room; after a ViewReset the roster has the teams instead.
     */
    @Value
    public static class TeamChange implements ServerMessage {
        List<TeamOfTank> tanks;

        static TeamChange read(PacketReader r) {
            int n = r.count();
            List<TeamOfTank> tanks = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                tanks.add(new TeamOfTank(r.u8(), r.u8()));
            }
            return new TeamChange(Collections.unmodifiableList(tanks));
        }

        public static void begin(PacketWriter w) {
            w.begin(MessageType.TEAM_CHANGE);
            w.beginList();
        }

        public static void item(PacketWriter w, int tankId, int team) {
            w.u8(tankId).u8(team);
        }

        /** An empty list removes the whole message. */
        public static void end(PacketWriter w, int count) {
            Lists.end(w, count);
        }

        @Override
        public int type() {
            return MessageType.TEAM_CHANGE;
        }

        @Override
        public void write(PacketWriter w) {
            begin(w);
            for (TeamOfTank t : tanks) {
                item(w, t.tankId, t.team);
            }
            end(w, tanks.size());
        }
    }

    @Value
    public static class TeamOfTank {
        int tankId;
        int team;
    }
}
