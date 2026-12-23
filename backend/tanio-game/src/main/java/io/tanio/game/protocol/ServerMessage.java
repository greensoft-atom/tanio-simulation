package io.tanio.game.protocol;

import lombok.Value;

/**
 * A message from the server to the client (game-protocol.md §5). The classes are in {@link RoomMessages} (§5.1),
 * {@link SelfMessages} (§5.2) and {@link ViewMessages} (§5.3). Each class writes and reads its own body. Messages that the
 * game-server sends every tick also have static write methods that take the values, so a packet makes no garbage.
 *
 * <p>All numbers are wire values: positions in 1/64 u, angles in steps, health as frac8 (see {@link Values}).
 */
public interface ServerMessage {

    int type();

    /** Writes the whole message: type, length, body. A list message with an empty list writes nothing. */
    void write(PacketWriter w);

    /**
     * Reads the body of a message whose type {@link PacketReader#nextMessage()} returned.
     *
     * @return the message; {@link Unknown} for a type this version doesn't know (its body is skipped)
     */
    static ServerMessage read(int type, PacketReader r) {
        switch (type) {
            case MessageType.WELCOME:
                return RoomMessages.Welcome.read(r);
            case MessageType.WALLS:
                return RoomMessages.Walls.read(r);
            case MessageType.REFUSED:
                return new RoomMessages.Refused(r.u8(), r.str(Protocol.MAX_TEXT));
            case MessageType.KICK:
                return new RoomMessages.Kick(r.u8(), r.str(Protocol.MAX_TEXT));
            case MessageType.TICK:
                return new RoomMessages.Tick(r.u32(), r.u16());
            case MessageType.PONG:
                return new RoomMessages.Pong(r.u32());
            case MessageType.NOTICE:
                return new RoomMessages.Notice(r.u8(), r.u16());
            case MessageType.VIEW_RESET:
                return new RoomMessages.ViewReset();
            case MessageType.ROSTER_ADD:
                return RoomMessages.RosterAdd.read(r);
            case MessageType.ROSTER_REMOVE:
                return new RoomMessages.RosterRemove(Lists.u8s(r));
            case MessageType.LEADERBOARD:
                return RoomMessages.Leaderboard.read(r);
            case MessageType.TANK_DEATH:
                return new RoomMessages.TankDeath(r.u8(), r.u8(), r.u8());
            case MessageType.SELF_MOTION:
                return new SelfMessages.SelfMotion(r.f32(), r.f32(), r.f32(), r.f32(), r.u16());
            case MessageType.SELF_STATE:
                return SelfMessages.SelfState.read(r);
            case MessageType.LIFE_START:
                return new SelfMessages.LifeStart(r.u8());
            case MessageType.LIFE_END:
                return SelfMessages.LifeEnd.read(r);
            case MessageType.SELF_VOLLEY:
                return new SelfMessages.SelfVolley(r.u16(), r.u16(), r.i16(), r.i16(), r.u16(), r.u16());
            case MessageType.TANK_ENTER:
                return ViewMessages.TankEnter.read(r);
            case MessageType.TANK_UPDATE:
                return ViewMessages.TankUpdate.read(r);
            case MessageType.TANK_LEAVE:
                return new ViewMessages.TankLeave(Lists.u8s(r));
            case MessageType.DRONES:
                return ViewMessages.Drones.read(r);
            case MessageType.VOLLEY:
                return new ViewMessages.Volley(r.u8(), r.u8(), r.u8(), r.u16(), r.i16(), r.i16(), r.u16(), r.u16());
            case MessageType.BULLET_END:
                return new ViewMessages.BulletEnd(Lists.u16s(r));
            case MessageType.SHAPE_ENTER:
                return ViewMessages.ShapeEnter.read(r);
            case MessageType.SHAPE_HEALTH:
                return ViewMessages.ShapeHealth.read(r);
            case MessageType.SHAPE_LEAVE:
                return ViewMessages.ShapeLeave.read(r);
            case MessageType.GEM_ENTER:
                return ViewMessages.GemEnter.read(r);
            case MessageType.GEM_LEAVE:
                return ViewMessages.GemLeave.read(r);
            case MessageType.MINE_ENTER:
                return ViewMessages.MineEnter.read(r);
            case MessageType.MINE_LEAVE:
                return ViewMessages.MineLeave.read(r);
            case MessageType.MINE_BLAST:
                return ViewMessages.MineBlast.read(r);
            case MessageType.MODE_STATE:
                return RoomMessages.ModeState.read(r);
            case MessageType.CHAT:
                return RoomMessages.Chat.read(r);
            case MessageType.TANK_EMOTE:
                return RoomMessages.TankEmote.read(r);
            case MessageType.GUILD_ORDER:
                return RoomMessages.GuildOrder.read(r);
            case MessageType.TEAM_CHANGE:
                return RoomMessages.TeamChange.read(r);
            default:
                return new Unknown(type);
        }
    }

    /** A message of a newer version. The client skips it (game-protocol.md §3.1). */
    @Value
    class Unknown implements ServerMessage {
        int type;

        @Override
        public int type() {
            return type;
        }

        @Override
        public void write(PacketWriter w) {
            throw new UnsupportedOperationException("an unknown message can't be written");
        }
    }
}
