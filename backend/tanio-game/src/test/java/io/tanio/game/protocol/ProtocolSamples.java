package io.tanio.game.protocol;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;

import io.tanio.game.protocol.ClientMessage.AddStat;
import io.tanio.game.protocol.ClientMessage.ChooseBuff;
import io.tanio.game.protocol.ClientMessage.ChooseClass;
import io.tanio.game.protocol.ClientMessage.Emote;
import io.tanio.game.protocol.ClientMessage.GuildCommand;
import io.tanio.game.protocol.ClientMessage.Hello;
import io.tanio.game.protocol.ClientMessage.Input;
import io.tanio.game.protocol.ClientMessage.Leave;
import io.tanio.game.protocol.ClientMessage.Ping;
import io.tanio.game.protocol.ClientMessage.QuickChat;
import io.tanio.game.protocol.ClientMessage.Respawn;
import io.tanio.game.protocol.ClientMessage.Resync;
import io.tanio.game.protocol.ClientMessage.UseItem;
import io.tanio.game.protocol.RoomMessages.Chat;
import io.tanio.game.protocol.RoomMessages.DominatorState;
import io.tanio.game.protocol.RoomMessages.GuildOrder;
import io.tanio.game.protocol.RoomMessages.Kick;
import io.tanio.game.protocol.RoomMessages.Leaderboard;
import io.tanio.game.protocol.RoomMessages.LeaderboardRow;
import io.tanio.game.protocol.RoomMessages.ModeState;
import io.tanio.game.protocol.RoomMessages.Notice;
import io.tanio.game.protocol.RoomMessages.Pong;
import io.tanio.game.protocol.RoomMessages.Refused;
import io.tanio.game.protocol.RoomMessages.RosterAdd;
import io.tanio.game.protocol.RoomMessages.RosterEntry;
import io.tanio.game.protocol.RoomMessages.RosterRemove;
import io.tanio.game.protocol.RoomMessages.TankDeath;
import io.tanio.game.protocol.RoomMessages.TankEmote;
import io.tanio.game.protocol.RoomMessages.TeamChange;
import io.tanio.game.protocol.RoomMessages.TeamOfTank;
import io.tanio.game.protocol.RoomMessages.TeamState;
import io.tanio.game.protocol.RoomMessages.Tick;
import io.tanio.game.protocol.RoomMessages.ViewReset;
import io.tanio.game.protocol.RoomMessages.Walls;
import io.tanio.game.protocol.RoomMessages.Welcome;
import io.tanio.game.protocol.RoomMessages.Welcome.Base;
import io.tanio.game.protocol.SelfMessages.BuffState;
import io.tanio.game.protocol.SelfMessages.Exp;
import io.tanio.game.protocol.SelfMessages.FinalStats;
import io.tanio.game.protocol.SelfMessages.Health;
import io.tanio.game.protocol.SelfMessages.ItemState;
import io.tanio.game.protocol.SelfMessages.LifeEnd;
import io.tanio.game.protocol.SelfMessages.LifeStart;
import io.tanio.game.protocol.SelfMessages.SelfMotion;
import io.tanio.game.protocol.SelfMessages.SelfState;
import io.tanio.game.protocol.SelfMessages.SelfVolley;
import io.tanio.game.protocol.SelfMessages.SkillPoints;
import io.tanio.game.protocol.ViewMessages.BulletEnd;
import io.tanio.game.protocol.ViewMessages.DronePlace;
import io.tanio.game.protocol.ViewMessages.Drones;
import io.tanio.game.protocol.ViewMessages.GemEnter;
import io.tanio.game.protocol.ViewMessages.GemEntry;
import io.tanio.game.protocol.ViewMessages.GemGone;
import io.tanio.game.protocol.ViewMessages.GemLeave;
import io.tanio.game.protocol.ViewMessages.MineBlast;
import io.tanio.game.protocol.ViewMessages.MineEnter;
import io.tanio.game.protocol.ViewMessages.MineEntry;
import io.tanio.game.protocol.ViewMessages.MineLeave;
import io.tanio.game.protocol.ViewMessages.ShapeEnter;
import io.tanio.game.protocol.ViewMessages.ShapeEntry;
import io.tanio.game.protocol.ViewMessages.ShapeGone;
import io.tanio.game.protocol.ViewMessages.ShapeHealth;
import io.tanio.game.protocol.ViewMessages.ShapeHealthEntry;
import io.tanio.game.protocol.ViewMessages.ShapeLeave;
import io.tanio.game.protocol.ViewMessages.TankChange;
import io.tanio.game.protocol.ViewMessages.TankEnter;
import io.tanio.game.protocol.ViewMessages.TankEntry;
import io.tanio.game.protocol.ViewMessages.TankLeave;
import io.tanio.game.protocol.ViewMessages.TankUpdate;
import io.tanio.game.protocol.ViewMessages.Volley;
import io.tanio.game.result.EndReason;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One or more examples of every message, with values as a real game would have them. Used by the round trip test and for the
 * test vectors (game-protocol.md §12). The name of a sample is the message name, with a note after a space if there are more.
 */
final class ProtocolSamples {

    /** Only the shape of a ticket; the protocol doesn't look inside. */
    static final String TICKET = "eyJhbGciOiJIUzI1NiJ9.eyJqdGkiOiIxIn0.c2lnbmF0dXJlLW9mLXRoZS1sb2JieQ";

    private ProtocolSamples() {
    }

    static Map<String, ClientMessage> client() {
        Map<String, ClientMessage> samples = new LinkedHashMap<>();
        samples.put("Hello", new Hello(Protocol.VERSION, TICKET, "2.0.0"));
        // the example of game-protocol.md §12
        samples.put("Input", new Input(258, 1000, 127, 0, 16384, Input.FIRE));
        samples.put("Input still", new Input(0, 0, 0, 0, 0, 0));
        samples.put("Input moving left down", new Input(65535, 65535, -90, -90, 40960, 0));
        samples.put("AddStat", new AddStat(5, 3));
        samples.put("ChooseClass", new ChooseClass(2));
        samples.put("ChooseBuff", new ChooseBuff(1));
        samples.put("Respawn", new Respawn());
        samples.put("Leave", new Leave());
        samples.put("Ping", new Ping(123456789L));
        samples.put("Resync", new Resync());
        samples.put("QuickChat", new QuickChat(Codes.CHANNEL_TEAM, 12));
        samples.put("Emote", new Emote(3));
        samples.put("GuildCommand", new GuildCommand(4, 0, 0, 0));
        samples.put("GuildCommand with a point", new GuildCommand(1, GuildCommand.FLAG_POINT, Values.pos(-12.5), Values.pos(40)));
        samples.put("UseItem", new UseItem(Codes.ITEM_MINE));
        return samples;
    }

    static Map<String, ServerMessage> server() {
        Map<String, ServerMessage> samples = new LinkedHashMap<>();
        // tick 1,000,000 is 13.9 hours after the start of the room; classes 0–8 unlocked
        samples.put("Welcome", new Welcome(Protocol.VERSION, Protocol.TICK_RATE, 1_000_000, 1, 200, "1-17", 7, 30, 1, 0x1FF,
                Codes.TEAM_NONE, emptyList()));
        // 2 Teams: Red, the bases in two corners (game-modes.md §6)
        samples.put("Welcome 2 Teams", new Welcome(Protocol.VERSION, Protocol.TICK_RATE, 1200, 2, 200, "1-18", 3, 30, 1, 0x1FF,
                Codes.TEAM_RED, asList(new Base(Codes.TEAM_BLUE, Values.pos(-200), Values.pos(-200), Values.pos(-140), Values.pos(-140)),
                        new Base(Codes.TEAM_RED, Values.pos(140), Values.pos(140), Values.pos(200), Values.pos(200)))));
        // 4 Teams: Green, a base in each corner of the bigger map (game-modes.md §7)
        samples.put("Welcome 4 Teams", new Welcome(Protocol.VERSION, Protocol.TICK_RATE, 1200, 3, 240, "1-19", 5, 30, 1, 0x1FF,
                Codes.TEAM_GREEN, asList(new Base(Codes.TEAM_BLUE, Values.pos(-240), Values.pos(-240), Values.pos(-180), Values.pos(-180)),
                        new Base(Codes.TEAM_RED, Values.pos(180), Values.pos(180), Values.pos(240), Values.pos(240)),
                        new Base(Codes.TEAM_GREEN, Values.pos(-240), Values.pos(180), Values.pos(-180), Values.pos(240)),
                        new Base(Codes.TEAM_PURPLE, Values.pos(180), Values.pos(-240), Values.pos(240), Values.pos(-180)))));
        // Maze: a corner of 4 × 3 cells of 20 u (game-modes.md §11); the real map is 16 × 16
        samples.put("Walls", Walls.of(20, new boolean[][] {
            {false, false, false, false},
            {false, true, true, false},
            {false, true, false, false}}));
        samples.put("Refused", new Refused(Codes.Refuse.TICKET_EXPIRED.code(), "The ticket expired"));
        samples.put("Kick", new Kick(Codes.Kick.IDLE.code(), "Idle for too long"));
        samples.put("Tick", new Tick(1_000_001, 258));
        samples.put("Tick before the first input", new Tick(1_000_001, Protocol.NO_INPUT_YET));
        samples.put("Pong", new Pong(123456789L));
        samples.put("Notice", new Notice(Codes.NOTICE_SERVER_STOP, 60));
        samples.put("ViewReset", new ViewReset());
        samples.put("RosterAdd", new RosterAdd(asList(
                new RosterEntry(7, 42, "Hero", 1234, 0, 0, 1, "", "", "SKIN_Tiger", "ACE"),
                new RosterEntry(9, 0, "SwiftFox", 3310, RosterEntry.FLAG_BOT, 0, 0, "", "", "", ""),
                new RosterEntry(12, 77, "탱크왕", 5, 0, 0, 3, "AVATAR_Crown", "CANNON_Gold", "", "탱크"))));
        samples.put("RosterAdd 2 Teams", new RosterAdd(asList(
                new RosterEntry(3, 43, "Blue1", 77, 0, Codes.TEAM_BLUE, 0, "", "", "", ""),
                new RosterEntry(4, 0, "RedBot", 3311, RosterEntry.FLAG_BOT, Codes.TEAM_RED, 0, "", "", "", ""))));
        samples.put("RosterAdd 4 Teams", new RosterAdd(asList(
                new RosterEntry(5, 44, "Green1", 78, 0, Codes.TEAM_GREEN, 0, "", "", "", ""),
                new RosterEntry(6, 0, "PurpleBot", 3312, RosterEntry.FLAG_BOT, Codes.TEAM_PURPLE, 0, "", "", "", ""))));
        samples.put("RosterRemove", new RosterRemove(singletonList(9)));
        samples.put("Leaderboard", new Leaderboard(asList(new LeaderboardRow(12, 61250), new LeaderboardRow(7, 5040),
                new LeaderboardRow(9, 980)), 2, 5040));
        samples.put("Leaderboard while dead", new Leaderboard(singletonList(new LeaderboardRow(12, 61250)), 0, 0));
        samples.put("TankDeath", new TankDeath(9, Codes.KILLER_TANK, 7));
        samples.put("TankDeath by a shape", new TankDeath(9, Codes.KILLER_SHAPE, 0));
        samples.put("TankDeath in an enemy base", new TankDeath(4, Codes.KILLER_BASE, 0));
        samples.put("TankDeath by a mine", new TankDeath(4, Codes.KILLER_MINE, 9));
        // a match room waiting for players: Blue has 2 of 3, Red 3 (game-modes.md §8)
        samples.put("ModeState waiting", new ModeState(ModeState.WAITING, 0, 3, 0, asList(new TeamState(Codes.TEAM_BLUE, 2, 0),
                new TeamState(Codes.TEAM_RED, 3, 0)), emptyList(), 0));
        // Domination, 8:20 left: Blue holds A and C, Red holds B, D is neutral; the last match was won by Red
        samples.put("ModeState Domination", new ModeState(ModeState.RUNNING, 500, 3, Codes.TEAM_RED, asList(
                new TeamState(Codes.TEAM_BLUE, 6, 2), new TeamState(Codes.TEAM_RED, 5, 1)), asList(new DominatorState(1, Codes.TEAM_BLUE),
                new DominatorState(2, Codes.TEAM_RED), new DominatorState(3, Codes.TEAM_BLUE), new DominatorState(4, Codes.TEAM_NONE)), 0));
        // Guild War 5 v 5 in overtime, 1:30 left: 24 kills each, the next kill wins; 30 kills would have won
        samples.put("ModeState Guild War", new ModeState(ModeState.OVERTIME, 90, 1, 0, asList(new TeamState(Codes.TEAM_BLUE, 5, 24),
                new TeamState(Codes.TEAM_RED, 4, 24)), emptyList(), 30));
        samples.put("RosterAdd Domination", new RosterAdd(asList(
                new RosterEntry(1, 0, "Dominator A", 0, RosterEntry.FLAG_BOT | RosterEntry.FLAG_DOMINATOR, Codes.TEAM_NONE, 0, "", "", "",
                        ""))));
        samples.put("Chat", new Chat(3, Codes.CHANNEL_TEAM, 12));
        samples.put("TankEmote", new TankEmote(3, 3));
        samples.put("GuildOrder", new GuildOrder(3, 1, GuildCommand.FLAG_POINT, Values.pos(-12.5), Values.pos(40)));
        // Tag: tank 5 was tagged by a Blue tank; tank 9 is Red again for the next match
        samples.put("TeamChange", new TeamChange(asList(new TeamOfTank(5, Codes.TEAM_BLUE), new TeamOfTank(9, Codes.TEAM_RED))));
        samples.put("SelfMotion", new SelfMotion(12.5f, -3.25f, 4.0f, 0.5f, 120));
        samples.put("SelfState", new SelfState(new Health(171, 350), new Exp(5040, 30),
                new SkillPoints(2, asList(4, 2, 4, 4, 4, 4, 4, 2)), 1, new BuffState(Protocol.NO_BUFF, 0), asList(2, 6),
                new FinalStats(asList(350f, 5.5f, 18f, 13f, 17f, 2.25f, 26f, 3f), 14.5f, 0.8125f),
                SelfState.FLAG_PROTECTED,
                asList(new ItemState(Codes.ITEM_LEVEL_UP, 3, 0, 0, 0), new ItemState(Codes.ITEM_MINE, 5, 0, 0, 0))));
        samples.put("SelfState health only", new SelfState(new Health(150, 350), null, null, null, null, null, null, null, null));
        samples.put("SelfState no class to choose", new SelfState(null, null, null, null, null, emptyList(), null, null, null));
        samples.put("SelfState items after a camouflage", new SelfState(null, null, null, null, null, null, null, null,
                asList(new ItemState(Codes.ITEM_LEVEL_UP, 2, ItemState.FLAG_BLOCKED, 0, 0),
                        new ItemState(Codes.ITEM_CAMOUFLAGE, 2, 0, 1200, 400))));
        samples.put("LifeStart", new LifeStart(14));
        samples.put("LifeEnd", new LifeEnd(EndReason.KILLED.code(), Codes.KILLER_TANK, 12, 5040, 4880, 3, 1, 125, 4, 245, 30, 14, 0));
        // Guild War: killed at level 22, the next life at 15 (half of it, but the start level), Respawn after 5 s
        samples.put("LifeEnd Guild War", new LifeEnd(EndReason.KILLED.code(), Codes.KILLER_TANK, 7, 26000, 4200, 2, 0, 40, 1, 180, 22,
                15, 5));
        samples.put("SelfVolley", new SelfVolley(258, 500, Values.pos(12.5), Values.pos(-3.25), 16384, Values.speed16(23)));
        samples.put("TankEnter", new TankEnter(asList(
                new TankEntry(9, Values.pos(20), Values.pos(-10), 64, 9, 15, 255, ViewMessages.TANK_FLAG_PROTECTED),
                new TankEntry(12, Values.pos(-180.5), Values.pos(199), 200, 13, 70, 1, ViewMessages.TANK_FLAG_FIRING))));
        samples.put("TankUpdate", new TankUpdate(asList(
                new TankChange(9, 12, -5, null, null, 66, null, 16, null, null),
                new TankChange(12, null, null, Values.pos(-150), Values.pos(190.25), null, 128, null, null, 0))));
        // every field once, all values different: so the order of the fields is fixed by the bytes (bits 1-6, then 0 and 2-6)
        samples.put("TankUpdate every field", new TankUpdate(asList(
                new TankChange(5, null, null, Values.pos(-20.5), Values.pos(33.25), 200, 77, 31, 14, 6),
                new TankChange(6, -3, 7, null, null, 17, 250, 45, 22, 5))));
        samples.put("TankLeave", new TankLeave(asList(9, 12)));
        samples.put("Drones", new Drones(12, 0b101, Values.speed16(10), asList(
                new DronePlace(Values.droneOffset(9), 0), new DronePlace(Values.droneOffset(-4.5), Values.droneOffset(7.79)))));
        samples.put("Drones change", new Drones(12, 0b100, Values.speed16(10), emptyList()));
        samples.put("Volley", new Volley(9, 9, 15, 501, Values.pos(20.5), Values.pos(-7), 49152, Values.speed16(22.5)));
        samples.put("BulletEnd", new BulletEnd(asList(500, 501)));
        samples.put("ShapeEnter", new ShapeEnter(asList(new ShapeEntry(1001, 0, Values.pos(10), Values.pos(10), 255),
                new ShapeEntry(1002, 2, Values.pos(-100), Values.pos(2), 128))));
        samples.put("ShapeHealth", new ShapeHealth(singletonList(new ShapeHealthEntry(1002, 96))));
        samples.put("ShapeLeave", new ShapeLeave(asList(new ShapeGone(1001, 7), new ShapeGone(1003, 0))));
        samples.put("GemEnter", new GemEnter(singletonList(new GemEntry(3, Values.pos(40), Values.pos(-20)))));
        samples.put("GemLeave", new GemLeave(singletonList(new GemGone(3, 7))));
        samples.put("TankEnter camouflaged teammate", new TankEnter(singletonList(
                new TankEntry(6, Values.pos(-150), Values.pos(-160), 32, 4, 20, 255, ViewMessages.TANK_FLAG_CAMOUFLAGED))));
        samples.put("MineEnter", new MineEnter(asList(new MineEntry(17, 9, Values.pos(30), Values.pos(-12.5), 0),
                new MineEntry(18, 9, Values.pos(31), Values.pos(-14), 30))));
        samples.put("MineLeave", new MineLeave(singletonList(17)));
        samples.put("MineBlast", new MineBlast(9, Values.pos(30), Values.pos(-12.5)));
        return samples;
    }
}
