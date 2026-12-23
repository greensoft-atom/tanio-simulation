package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.protocol.MessageType;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.SelfMessages;
import io.tanio.game.protocol.ServerMessage;
import io.tanio.game.protocol.ViewMessages;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a client knows, built only from the packets, with the rules of game-protocol.md §5 and §7: an update, a leave or a death
 * names only ids that the client knows, an enter only ids that it doesn't know, and the messages come in the order of §7.
 */
public final class ClientModel {

    /** The order of game-protocol.md §7; a packet's messages must not go back in it. */
    private static final Map<Integer, Integer> ORDER = new HashMap<>();

    static {
        int[][] groups = {
            {MessageType.WELCOME, MessageType.WALLS, MessageType.TICK, MessageType.PONG, MessageType.NOTICE, MessageType.REFUSED,
                MessageType.KICK},
            {MessageType.VIEW_RESET},
            {MessageType.ROSTER_ADD},
            {MessageType.TANK_LEAVE, MessageType.SHAPE_LEAVE, MessageType.GEM_LEAVE, MessageType.MINE_LEAVE},
            {MessageType.TANK_ENTER, MessageType.SHAPE_ENTER, MessageType.GEM_ENTER, MessageType.MINE_ENTER},
            {MessageType.TANK_UPDATE, MessageType.SHAPE_HEALTH},
            {MessageType.VOLLEY, MessageType.BULLET_END, MessageType.MINE_BLAST, MessageType.TANK_DEATH, MessageType.TEAM_CHANGE},
            {MessageType.CHAT, MessageType.TANK_EMOTE, MessageType.GUILD_ORDER},
            {MessageType.SELF_MOTION, MessageType.SELF_STATE, MessageType.SELF_VOLLEY, MessageType.LIFE_END, MessageType.LIFE_START},
            {MessageType.LEADERBOARD, MessageType.MODE_STATE},
            {MessageType.ROSTER_REMOVE},
        };
        for (int g = 0; g < groups.length; g++) {
            for (int type : groups[g]) {
                ORDER.put(type, g);
            }
        }
    }

    public final Map<Integer, Long> roster = new HashMap<>();
    public final Set<Integer> tanks = new HashSet<>();
    public final Set<Integer> shapes = new HashSet<>();
    public final Set<Integer> gems = new HashSet<>();
    /** Mine id → owner tank id. */
    public final Map<Integer, Integer> mines = new HashMap<>();
    /** The last flags of every tank in view. */
    public final Map<Integer, Integer> tankFlags = new HashMap<>();
    public final List<ViewMessages.MineBlast> blasts = new ArrayList<>();
    /** The last item states of SelfState bit 8; null before the first. */
    public List<SelfMessages.ItemState> items;
    /** The guild tag of every tank in the roster, "" without a guild. */
    public final Map<Integer, String> guildTags = new HashMap<>();
    /** The team of every tank in the roster (2 Teams), 0 without teams. */
    public final Map<Integer, Integer> teams = new HashMap<>();
    public final List<RoomMessages.Chat> chats = new ArrayList<>();
    public final List<RoomMessages.TankEmote> emotes = new ArrayList<>();
    /** The last ModeState of a match room; null before the first. */
    public RoomMessages.ModeState modeState;
    public int ownTankId = -1;
    public boolean welcomed;
    public RoomMessages.Welcome welcome;
    /** The walls of a Maze room, from the Welcome packet; null in other modes. */
    public RoomMessages.Walls walls;

    void apply(List<ServerMessage> packet) {
        int group = 0;
        int previous = -1;
        for (ServerMessage m : packet) {
            int type = m.type();
            if (type == MessageType.WALLS) {
                assertThat(previous).as("Walls come right after the Welcome").isEqualTo(MessageType.WELCOME);
            }
            previous = type;
            if (type != MessageType.DRONES) { // Drones follows its TankEnter, or comes with the updates
                int g = ORDER.get(type);
                assertThat(g).as("%s comes too late in the packet %s", MessageType.name(type), FakeConnection.types(packet))
                        .isGreaterThanOrEqualTo(group);
                group = g;
            }
            apply(m);
        }
    }

    private void apply(ServerMessage m) {
        if (m instanceof RoomMessages.Welcome) {
            welcomed = true;
            welcome = (RoomMessages.Welcome) m;
            ownTankId = welcome.getYourTankId();
            walls = null;
            roster.clear();
            guildTags.clear();
            teams.clear();
        } else if (m instanceof RoomMessages.Walls) {
            walls = (RoomMessages.Walls) m;
        } else if (m instanceof RoomMessages.ModeState) {
            modeState = (RoomMessages.ModeState) m;
            for (RoomMessages.DominatorState d : modeState.getDominators()) {
                assertThat(roster).as("ModeState names a dominator that isn't in the roster").containsKey(d.getTankId());
            }
        } else if (m instanceof RoomMessages.ViewReset) { // the roster too: all of it follows (game-protocol.md §4)
            roster.clear();
            guildTags.clear();
            teams.clear();
            tanks.clear();
            tankFlags.clear();
            shapes.clear();
            gems.clear();
            mines.clear();
        } else if (m instanceof RoomMessages.RosterAdd) {
            for (RoomMessages.RosterEntry e : ((RoomMessages.RosterAdd) m).getTanks()) {
                assertThat(roster).as("RosterAdd of a tank in the roster").doesNotContainKey(e.getTankId());
                roster.put(e.getTankId(), e.getAccountId());
                teams.put(e.getTankId(), e.getTeam());
                guildTags.put(e.getTankId(), e.getGuildTag());
            }
        } else if (m instanceof RoomMessages.TeamChange) {
            for (RoomMessages.TeamOfTank t : ((RoomMessages.TeamChange) m).getTanks()) {
                assertThat(roster).as("TeamChange of a tank that isn't in the roster").containsKey(t.getTankId());
                teams.put(t.getTankId(), t.getTeam());
            }
        } else if (m instanceof RoomMessages.RosterRemove) {
            for (int id : ((RoomMessages.RosterRemove) m).getTankIds()) {
                assertThat(roster).as("RosterRemove of an unknown tank").containsKey(id);
                roster.remove(id);
                teams.remove(id);
                guildTags.remove(id);
                assertThat(tanks).as("a tank leaves the room but stays in the view").doesNotContain(id);
            }
        } else if (m instanceof ViewMessages.TankEnter) {
            for (ViewMessages.TankEntry e : ((ViewMessages.TankEnter) m).getTanks()) {
                assertThat(roster).as("TankEnter of a tank that isn't in the roster").containsKey(e.getId());
                assertThat(e.getId()).as("TankEnter of the own tank").isNotEqualTo(ownTankId);
                assertThat(tanks.add(e.getId())).as("TankEnter of a known tank %s", e.getId()).isTrue();
                tankFlags.put(e.getId(), e.getFlags());
            }
        } else if (m instanceof ViewMessages.TankUpdate) {
            for (ViewMessages.TankChange c : ((ViewMessages.TankUpdate) m).getTanks()) {
                assertThat(tanks).as("TankUpdate of an unknown tank").contains(c.getId());
                if (c.getFlags() != null) {
                    tankFlags.put(c.getId(), c.getFlags());
                }
            }
        } else if (m instanceof ViewMessages.TankLeave) {
            for (int id : ((ViewMessages.TankLeave) m).getIds()) {
                assertThat(tanks.remove(id)).as("TankLeave of an unknown tank %s", id).isTrue();
                tankFlags.remove(id);
            }
        } else if (m instanceof ViewMessages.Drones) {
            int id = ((ViewMessages.Drones) m).getTankId();
            assertThat(id == ownTankId || tanks.contains(id)).as("Drones of an unknown tank %s", id).isTrue();
        } else if (m instanceof ViewMessages.ShapeEnter) {
            for (ViewMessages.ShapeEntry e : ((ViewMessages.ShapeEnter) m).getShapes()) {
                assertThat(shapes.add(e.getId())).as("ShapeEnter of a known shape %s", e.getId()).isTrue();
            }
        } else if (m instanceof ViewMessages.ShapeHealth) {
            for (ViewMessages.ShapeHealthEntry e : ((ViewMessages.ShapeHealth) m).getShapes()) {
                assertThat(shapes).as("ShapeHealth of an unknown shape").contains(e.getId());
            }
        } else if (m instanceof ViewMessages.ShapeLeave) {
            for (ViewMessages.ShapeGone e : ((ViewMessages.ShapeLeave) m).getShapes()) {
                assertThat(shapes.remove(e.getId())).as("ShapeLeave of an unknown shape %s", e.getId()).isTrue();
            }
        } else if (m instanceof ViewMessages.GemEnter) {
            for (ViewMessages.GemEntry e : ((ViewMessages.GemEnter) m).getGems()) {
                assertThat(gems.add(e.getId())).as("GemEnter of a known gem %s", e.getId()).isTrue();
            }
        } else if (m instanceof ViewMessages.GemLeave) {
            for (ViewMessages.GemGone e : ((ViewMessages.GemLeave) m).getGems()) {
                assertThat(gems.remove(e.getId())).as("GemLeave of an unknown gem %s", e.getId()).isTrue();
            }
        } else if (m instanceof ViewMessages.MineEnter) {
            for (ViewMessages.MineEntry e : ((ViewMessages.MineEnter) m).getMines()) {
                assertThat(e.getOwnerTankId() == ownTankId || roster.containsKey(e.getOwnerTankId())).as("a mine of an unknown tank")
                        .isTrue();
                assertThat(mines.put(e.getId(), e.getOwnerTankId())).as("MineEnter of a known mine %s", e.getId()).isNull();
            }
        } else if (m instanceof ViewMessages.MineLeave) {
            for (int id : ((ViewMessages.MineLeave) m).getIds()) {
                assertThat(mines.remove(id)).as("MineLeave of an unknown mine %s", id).isNotNull();
            }
        } else if (m instanceof ViewMessages.MineBlast) {
            blasts.add((ViewMessages.MineBlast) m);
        } else if (m instanceof SelfMessages.SelfState) {
            SelfMessages.SelfState state = (SelfMessages.SelfState) m;
            if (state.getItems() != null) {
                items = state.getItems();
            }
        } else if (m instanceof RoomMessages.TankDeath) {
            assertThat(roster).as("TankDeath of a tank that isn't in the roster").containsKey(((RoomMessages.TankDeath) m).getVictimId());
        } else if (m instanceof RoomMessages.Chat) {
            RoomMessages.Chat chat = (RoomMessages.Chat) m;
            assertThat(chat.getTankId() == ownTankId || roster.containsKey(chat.getTankId())).as("Chat of an unknown tank").isTrue();
            chats.add(chat);
        } else if (m instanceof RoomMessages.TankEmote) {
            RoomMessages.TankEmote emote = (RoomMessages.TankEmote) m;
            assertThat(emote.getTankId() == ownTankId || roster.containsKey(emote.getTankId())).as("TankEmote of an unknown tank")
                    .isTrue();
            emotes.add(emote);
        } else if (m instanceof RoomMessages.Leaderboard) {
            for (RoomMessages.LeaderboardRow row : ((RoomMessages.Leaderboard) m).getRows()) {
                assertThat(row.getTankId() == ownTankId || roster.containsKey(row.getTankId())).as("a leaderboard row of an unknown tank")
                        .isTrue();
            }
        }
    }
}
