package io.tanio.game.protocol;

import lombok.Value;

/**
 * A message from the client to the server (game-protocol.md §4). Each class writes and reads its own body, so the two
 * directions can't differ. The game-server reads them, the load test and the tests write them.
 */
public interface ClientMessage {

    int type();

    /** Writes the whole message: type, length, body. */
    void write(PacketWriter w);

    /**
     * Reads the body of a message whose type {@link PacketReader#nextMessage()} returned.
     *
     * @return the message, or null for a type this version doesn't know (it's skipped)
     */
    static ClientMessage read(int type, PacketReader r) {
        switch (type) {
            case MessageType.HELLO:
                return new Hello(r.u16(), r.str(Protocol.MAX_TICKET), r.str(Protocol.MAX_CLIENT_VERSION));
            case MessageType.INPUT:
                return new Input(r.u16(), r.u16(), r.i8(), r.i8(), r.u16(), r.u8());
            case MessageType.ADD_STAT:
                return new AddStat(r.u8(), r.u8());
            case MessageType.CHOOSE_CLASS:
                return new ChooseClass(r.u8());
            case MessageType.CHOOSE_BUFF:
                return new ChooseBuff(r.u8());
            case MessageType.RESPAWN:
                return new Respawn();
            case MessageType.LEAVE:
                return new Leave();
            case MessageType.PING:
                return new Ping(r.u32());
            case MessageType.RESYNC:
                return new Resync();
            case MessageType.USE_ITEM:
                return new UseItem(r.u8());
            case MessageType.QUICK_CHAT:
                return new QuickChat(r.u8(), r.u16());
            case MessageType.EMOTE:
                return new Emote(r.u16());
            case MessageType.GUILD_COMMAND:
                return new GuildCommand(r.u8(), r.u8(), r.i16(), r.i16());
            default:
                return null;
        }
    }

    /** First message of every connection. */
    @Value
    class Hello implements ClientMessage {
        int protocolVersion;
        String ticket;
        String clientVersion;

        @Override
        public int type() {
            return MessageType.HELLO;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u16(protocolVersion).str(ticket).str(clientVersion).end();
        }
    }

    /** One step of 50 ms of the client (game-protocol.md §8). */
    @Value
    class Input implements ClientMessage {
        public static final int FIRE = 1;

        /** Starts at 0 on every connection, + 1 per step, wraps at 65,536. */
        int seq;
        /** Low 16 bits of the newest Tick.tick received. */
        int lastTick;
        /** Move = (moveX, moveZ) / 127: direction × strength; longer than 1 counts as 1. */
        int moveX;
        int moveZ;
        /** ang16 */
        int aim;
        int buttons;

        public boolean fires() {
            return (buttons & FIRE) != 0;
        }

        @Override
        public int type() {
            return MessageType.INPUT;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u16(seq).u16(lastTick).i8(moveX).i8(moveZ).u16(aim).u8(buttons).end();
        }
    }

    /** Spend up to `count` skill points on one stat. */
    @Value
    class AddStat implements ClientMessage {
        /** 0–7, see Stat */
        int stat;
        int count;

        @Override
        public int type() {
            return MessageType.ADD_STAT;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(stat).u8(count).end();
        }
    }

    @Value
    class ChooseClass implements ClientMessage {
        int classId;

        @Override
        public int type() {
            return MessageType.CHOOSE_CLASS;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(classId).end();
        }
    }

    @Value
    class ChooseBuff implements ClientMessage {
        int buffId;

        @Override
        public int type() {
            return MessageType.CHOOSE_BUFF;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(buffId).end();
        }
    }

    /** A new life after a death. */
    @Value
    class Respawn implements ClientMessage {
        @Override
        public int type() {
            return MessageType.RESPAWN;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).end();
        }
    }

    /** Ends the life and the connection. */
    @Value
    class Leave implements ClientMessage {
        @Override
        public int type() {
            return MessageType.LEAVE;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).end();
        }
    }

    @Value
    class Ping implements ClientMessage {
        /** Any client clock in ms; Pong returns it. */
        long clientTime;

        @Override
        public int type() {
            return MessageType.PING;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u32(clientTime).end();
        }
    }

    /** The client found a tank, shape or gem id it doesn't know: the server sends the whole view again. */
    @Value
    class Resync implements ClientMessage {
        @Override
        public int type() {
            return MessageType.RESYNC;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).end();
        }
    }

    /** A phrase of the quick-chat catalog (lobby.md §9) to the room or to the own team. */
    @Value
    class QuickChat implements ClientMessage {
        /** Codes.CHANNEL_ROOM or CHANNEL_TEAM */
        int channel;
        int phraseId;

        @Override
        public int type() {
            return MessageType.QUICK_CHAT;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(channel).u16(phraseId).end();
        }
    }

    /** An emote of the catalog, shown above the own tank. */
    @Value
    class Emote implements ClientMessage {
        int emoteId;

        @Override
        public int type() {
            return MessageType.EMOTE;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u16(emoteId).end();
        }
    }

    /**
     * A battle command of a guild leader or vice (guild.md §4, D173): a command of the catalog, and a point on the map if flag bit 0 is
     * set (else x and z are 0). The server shows it to the guild mates on the sender's team.
     */
    @Value
    class GuildCommand implements ClientMessage {
        public static final int FLAG_POINT = 1;

        int commandId;
        int flags;
        /** pos, in 1/64 u (Values.pos) */
        int x;
        int z;

        @Override
        public int type() {
            return MessageType.GUILD_COMMAND;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(commandId).u8(flags).i16(x).i16(z).end();
        }
    }

    /** Use one piece of equipment: Codes.ITEM_* (economy-and-shop.md §4.1). */
    @Value
    class UseItem implements ClientMessage {
        int item;

        @Override
        public int type() {
            return MessageType.USE_ITEM;
        }

        @Override
        public void write(PacketWriter w) {
            w.begin(type()).u8(item).end();
        }
    }
}
