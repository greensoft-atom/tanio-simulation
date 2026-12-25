package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.GameDay;
import io.tanio.common.data.Seasons;
import io.tanio.common.error.ApiException;
import io.tanio.game.data.GameData;
import io.tanio.game.data.Mode;
import io.tanio.game.data.RuleSet;
import io.tanio.game.ticket.JoinTicket;
import io.tanio.game.ticket.TicketCodec;
import io.tanio.lobby.game.application.GameNode;
import io.tanio.lobby.game.application.NodeApi;
import io.tanio.lobby.game.application.NodeStatus;
import io.tanio.lobby.guild.application.GuildChallenges;
import io.tanio.lobby.guild.application.GuildMatches;
import io.tanio.lobby.guild.application.GuildRatings;
import io.tanio.lobby.guild.application.GuildWarNotReady;
import io.tanio.lobby.guild.application.GuildWarSettings;
import io.tanio.lobby.guild.domain.GuildChallenge;
import io.tanio.lobby.guild.domain.GuildChallengeStatus;
import io.tanio.lobby.guild.domain.GuildTier;
import io.tanio.lobby.play.application.PartyNotReady;
import io.tanio.lobby.play.application.PlayService;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Guild War and Guild Clash in the lobby (guild-battles.md §3–§7, D165, D175, D179): a guild match is stored after the checks, gets a
 * new closed room with the lineups and a ticket for each starter, and its result rates, scores and pays the guilds once (a clash by
 * the place of each side); a starter gets back into its room; the timeout, an admin, a refused room; challenges; the daily limits; the
 * boards; the seasons (§5.1, D182). The squads come in LobbySocketTest.
 */
class GuildWarTest extends ApiTest {

    private static final AtomicInteger NEXT_TAG = new AtomicInteger(700);
    private static final String LONG_AGO = "2026-01-01 00:00:00";
    private static final LocalDate SEED_FIRST_DAY = LocalDate.parse("2026-12-21");
    private final TicketCodec codec = new TicketCodec(TICKET_SECRET);

    @Autowired
    PlayService play;
    @Autowired
    GuildMatches matches;
    @Autowired
    Seasons seasons;
    @Autowired
    GameDay gameDay;
    @Autowired
    GuildChallenges challenges;
    @Autowired
    GameData gameData;

    /** One guild of the test: its id and five members for long enough, the leader first. */
    private static final class Team {
        final long guildId;
        final List<Long> members;

        Team(long guildId, List<Long> members) {
            this.guildId = guildId;
            this.members = members;
        }

        GuildMatches.Side side() {
            return new GuildMatches.Side(guildId, members);
        }
    }

    /** Guild War and Guild Clash are on; only node 2 plays them. */
    @BeforeEach
    void guildWarOn() throws Exception {
        setting("mode.GUILD_WAR.enabled", 1);
        setting("mode.GUILD_CLASH.enabled", 1);
        setting("guild.treasury-daily-cap", 1000);
        nodes.node(2).playable.add("GUILD_WAR");
        nodes.node(2).playable.add("GUILD_CLASH");
        poll();
    }

    @AfterEach
    void normalLimits() throws Exception {
        setting("mode.GUILD_WAR.enabled", 0);
        setting("mode.GUILD_CLASH.enabled", 0);
        setting("guild-war.rated-per-pair", 3);
        setting("guild-war.paid-matches", 10);
    }

    @Test
    void aRankedWarGetsANewClosedRoomAndItsResultRatesScoresAndPaysBothGuildsOnce() throws Exception {
        Team blue = team();
        Team red = team();
        nodes.node(2).rooms.add(new NodeStatus.RoomRow("2-7", "GUILD_WAR", 3, 0, 0, 15, 0.5, null)); // a guild match never shares
        poll();

        PlayService.GuildRoom room = start(blue, red, null);

        assertThat(room.getNode().getId()).as("node 1 doesn't play GUILD_WAR").isEqualTo(2);
        assertThat(room.getAnswers().keySet()).containsExactlyElementsOf(starters(blue, red));
        NodeApi.Lineup lineup = nodes.node(2).lineups.get(0);
        assertThat(lineup.getGuildMatchId()).isEqualTo(room.getGuildMatchId());
        assertThat(lineup.isFriendly()).isFalse();
        assertThat(lineup.getRuleSet()).isEqualTo(RuleSet.KILLS);
        assertThat(lineup.getSides()).extracting(NodeApi.Side::getTeam, NodeApi.Side::getGuildId, NodeApi.Side::getAccountIds)
                .containsExactly(tuple(1, blue.guildId, blue.members), tuple(2, red.guildId, red.members));
        for (Long starter : starters(blue, red)) {
            JoinTicket ticket = codec.read(room.getAnswers().get(starter).getTicket(), clock.instant());
            assertThat(ticket.getRoomId()).isEqualTo(room.getRoomId()).isNotEqualTo("2-7");
            assertThat(ticket.getMode().name()).isEqualTo("GUILD_WAR");
            assertThat(ticket.getGuildId()).isEqualTo(blue.members.contains(starter) ? blue.guildId : red.guildId);
            assertThat(ticket.getBonusPct().toArray()[0]).as("NORMAL stats: the bonuses").isEqualTo(6.0);
            assertThat(Long.bitCount(ticket.getClassMask())).as("the own classes").isEqualTo(3);
        }
        long id = room.getGuildMatchId();
        assertThat(status(id)).as("its room is marked before the tickets").isEqualTo("RESERVED");
        JsonNode details = get(ADMIN, "/admin/lobby/guild-matches/{id}", id).getBody();
        assertThat(details.get("kind").asText()).isEqualTo("RANKED");
        assertThat(details.get("ruleSet").asText()).isEqualTo("KILLS");
        assertThat(details.get("statPolicy").asText()).isEqualTo("NORMAL");
        assertThat(details.get("rated").asBoolean()).isTrue();
        assertThat(details.get("players")).hasSize(10);

        UUID matchId = UUID.randomUUID();
        String result = result(matchId, id, 1, "GOAL", part(blue.members.get(0), 1, 4, 300), part(blue.members.get(1), 1, 3, 280),
                part(blue.members.get(2), 1, 0, 290), part(blue.members.get(3), 1, 0, 100), part(blue.members.get(4), 1, 0, 50),
                part(red.members.get(0), 2, 2, 300), part(red.members.get(1), 2, 1, 300), part(red.members.get(2), 2, 0, 300),
                part(red.members.get(3), 2, 0, 300), part(newAccount(), 2, 9, 300));
        assertDone(events(result));

        assertThat(status(id)).isEqualTo("FINISHED");
        assertThat(rating(blue)).as("Elo, K 32, both at 1,000").isEqualTo("1016 1");
        assertThat(rating(red)).isEqualTo("984 1");
        assertThat(weekPoints(blue)).isEqualTo(30);
        assertThat(weekPoints(red)).isEqualTo(5);
        assertThat(treasury(blue)).as("(5 × 40 + 7 kills) × 102 %").isEqualTo(211);
        assertThat(treasury(red)).as("4 played: 4 × 10 × 102 %; the stranger's kills don't count").isEqualTo(40);
        assertThat(exp(blue)).as("2 × (7 kills × 1 + 5 × 10 for the win)").isEqualTo(114);
        assertThat(exp(red)).isEqualTo(6);
        assertThat(db.queryForObject("SELECT GROUP_CONCAT(CONCAT(team, ':', score, ':', place, ':', rating_before, '>', rating_after,"
                + " ':', treasury_reward) ORDER BY team) FROM guild_match_side WHERE guild_match_id = ?", String.class, id))
                .isEqualTo("1:7:1:1000>1016:211,2:3:2:1000>984:40");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM guild_match_player WHERE guild_match_id = ? AND played", Long.class, id))
                .isEqualTo(9);

        assertDone(events(result.replace("'eventId': '" + matchId, "'eventId': '" + UUID.randomUUID())));
        assertThat(rating(blue)).as("a second result changes nothing").isEqualTo("1016 1");
        assertThat(treasury(blue)).isEqualTo(211);

        JsonNode board = get(blue.members.get(3), "/social/guild-boards?board=rating").getBody();
        assertThat(entry(board, blue.guildId).get("value").asLong()).isEqualTo(1016);
        assertThat(entry(board, blue.guildId).get("rankedWars").asInt()).isEqualTo(1);
        assertThat(entry(board, blue.guildId).get("rank").asInt()).isLessThan(entry(board, red.guildId).get("rank").asInt());
        JsonNode week = get(blue.members.get(3), "/social/guild-boards?board=week").getBody();
        assertThat(entry(week, red.guildId).get("value").asLong()).isEqualTo(5);
        assertThat(entry(week, red.guildId).get("rankedWars").asInt()).isEqualTo(1);
        assertThat(get(blue.members.get(3), "/social/guild-boards?board=season").errorCode()).isEqualTo("VALIDATION_FAILED");
        JsonNode list = get(ADMIN, "/admin/lobby/guilds/{id}/matches", red.guildId).getBody();
        assertThat(list.at("/items/0/guildMatchId").asLong()).isEqualTo(id);
        assertThat(list.at("/items/0/sides/1/guild/guildId").asLong()).isEqualTo(red.guildId);
        JsonNode mine = get(red.members.get(4), "/social/guild/matches").getBody();
        assertThat(mine.at("/items/0/sides/0/treasuryReward").asLong()).as("any member sees it").isEqualTo(211);
        assertThat(get(newAccount(), "/social/guild/matches").errorCode()).isEqualTo("GUILD_NONE");
    }

    @Test
    void aStarterGetsBackIntoItsOpenGuildMatchAndNobodyElseGetsIn() throws Exception {
        Team blue = team();
        Team red = team();
        PlayService.GuildRoom room = start(blue, red, null);
        long starter = red.members.get(2);
        clock.goForward(Duration.ofSeconds(2));

        Answer back = play(starter, "GUILD_WAR", 1);
        assertThat(back.getStatus()).as(back.getBody().toString()).isEqualTo(200);
        assertThat(codec.read(back.text("ticket"), clock.instant()).getRoomId()).isEqualTo(room.getRoomId());
        assertThat(nodes.node(2).reservations).containsExactly(room.getRoomId() + ":" + starter);
        assertThat(play(newAccount(), "GUILD_WAR", 1).errorCode()).isEqualTo("PLAY_MODE_CLOSED");
        clock.goForward(Duration.ofSeconds(2));
        assertThat(play(starter, "GUILD_WAR", 2).errorCode()).isEqualTo("PLAY_GAME_DATA_MISMATCH");
        clock.goForward(Duration.ofSeconds(2));
        setting("mode.GUILD_WAR.enabled", 0);
        assertThat(play(starter, "GUILD_WAR", 1).getStatus()).as("a way back stays open").isEqualTo(200);
        clock.goForward(Duration.ofSeconds(2));
        nodes.node(2).refusals.add("NODE_FAILED");
        Answer hiccup = play(starter, "GUILD_WAR", 1);
        assertThat(hiccup.getStatus()).as("the node may answer the next time").isEqualTo(503);
        assertThat(hiccup.errorCode()).isEqualTo("PLAY_UNAVAILABLE");
        clock.goForward(Duration.ofSeconds(2));
        nodes.node(2).refusals.add("ROOM_GONE");
        assertThat(play(starter, "GUILD_WAR", 1).errorCode()).isEqualTo("PLAY_GUILD_MATCH_OVER");

        Answer voided = post(ADMIN, "/admin/lobby/guild-matches/{id}/void", "{'reason': 'only a test'}", room.getGuildMatchId());
        assertThat(voided.getStatus()).as(voided.getBody().toString()).isEqualTo(200);
        assertThat(voided.text("status")).isEqualTo("VOID");
        assertThat(voided.text("endReason")).isEqualTo("ADMIN");
        assertThat(post(ADMIN, "/admin/lobby/guild-matches/{id}/void", "{'reason': 'again'}", room.getGuildMatchId()).errorCode())
                .isEqualTo("GUILD_MATCH_ENDED");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM admin_audit WHERE action = 'GUILD_MATCH_VOID' AND target_id = ?", Long.class,
                String.valueOf(room.getGuildMatchId()))).isEqualTo(1);
        clock.goForward(Duration.ofSeconds(2));
        assertThat(play(starter, "GUILD_WAR", 1).errorCode()).isEqualTo("PLAY_MODE_CLOSED");

        assertDone(events(result(UUID.randomUUID(), room.getGuildMatchId(), 1, "GOAL", part(blue.members.get(0), 1, 5, 300))));
        assertThat(status(room.getGuildMatchId())).as("a result after the end").isEqualTo("VOID");
        assertThat(rating(blue)).isNull();
        assertThat(get(ADMIN, "/admin/lobby/guild-matches/{id}", 999_999_999).errorCode()).isEqualTo("GUILD_MATCH_NOT_FOUND");
    }

    @Test
    void startersThatCantPlayStopTheWarBeforeAnythingIsStored() throws Exception {
        Team blue = team();
        Team red = team();
        long before = count();
        long playing = blue.members.get(1);
        nodes.node(1).room("1-5", 6, 0, 31);
        nodes.node(1).session(playing, "1-5", true);
        poll();
        assertThatThrownBy(() -> start(blue, red, null)).isInstanceOf(PartyNotReady.class)
                .extracting(e -> ((PartyNotReady) e).getAccountIds()).isEqualTo(Arrays.asList(playing));
        assertThat(count()).isEqualTo(before);
        assertThat(nodes.node(2).lineups).isEmpty();

        nodes.node(1).sessions.clear();
        poll();
        long fresh = red.members.get(4);
        String hourAgo = clock.instant().minus(Duration.ofHours(1)).toString().replace('T', ' ').replace("Z", ""); // UTC, as stored
        db.update("UPDATE guild_member SET joined_at = ? WHERE account_id = ?", hourAgo, fresh);
        assertThatThrownBy(() -> start(blue, red, null)).isInstanceOf(GuildWarNotReady.class)
                .extracting(e -> ((GuildWarNotReady) e).getAccountIds()).isEqualTo(Arrays.asList(fresh));
        assertThat(count()).as("the checks of the database roll back").isEqualTo(before);

        longAgo(fresh);
        profiles.banned.add(red.members.get(3));
        assertThatThrownBy(() -> start(blue, red, null)).isInstanceOf(PartyNotReady.class)
                .extracting(e -> ((PartyNotReady) e).getAccountIds()).isEqualTo(Arrays.asList(red.members.get(3)));
        profiles.banned.clear();

        Map<Long, Integer> versions = versions(starters(blue, red));
        long old = red.members.get(1);
        versions.put(old, 2);
        assertThatThrownBy(() -> play.playGuildMatch(Mode.GUILD_WAR, starters(blue, red), versions, new Store(blue, red, null)))
                .as("the version of most starters counts").isInstanceOf(PartyNotReady.class)
                .extracting(e -> ((PartyNotReady) e).getAccountIds()).isEqualTo(Arrays.asList(old));

        nodes.node(2).refusals.add("NODE_FULL");
        Store store = new Store(blue, red, null);
        assertThatThrownBy(() -> play.playGuildMatch(Mode.GUILD_WAR, starters(blue, red), versions(starters(blue, red)), store))
                .hasMessageContaining("No game-server can open a room");
        matches.notStarted(store.stored, true);
        assertThat(status(store.stored)).isEqualTo("VOID");
        assertThat(endReason(store.stored)).isEqualTo("NO_ROOM");
        for (Long starter : starters(blue, red)) {
            assertThat(gameNodes.place(starter)).as("no ticket for anybody").isEmpty();
        }
    }

    @Test
    void aGuildMatchThatEndsWhileItsRoomOpensGivesNoTickets() throws Exception {
        Team blue = team();
        Team red = team();
        Store store = new Store(blue, red, null) {
            @Override
            public GuildMatches.Created store() {
                GuildMatches.Created created = super.store();
                db.update("UPDATE guild_match SET status = 'VOID', end_reason = 'ADMIN' WHERE id = ?", stored); // an admin, meanwhile
                return created;
            }
        };
        assertThatThrownBy(() -> play.playGuildMatch(Mode.GUILD_WAR, starters(blue, red), versions(starters(blue, red)), store))
                .isInstanceOf(ApiException.class).extracting(e -> ((ApiException) e).getCode()).isEqualTo("GUILD_MATCH_ENDED");
        assertThat(nodes.node(2).lineups).as("the room was opened").isNotEmpty();
        for (Long starter : starters(blue, red)) {
            assertThat(gameNodes.place(starter)).as("no ticket for anybody").isEmpty();
        }
        matches.notStarted(store.stored, false);
        assertThat(endReason(store.stored)).as("an ended match stays as it is").isEqualTo("ADMIN");
        assertThat(matches.details(store.stored).getRoomId()).isNull();
    }

    @Test
    void aChallengeIsAcceptedOnceAndPlaysAFriendlyMatchThatGivesTheGuildsNothing() throws Exception {
        Team blue = team();
        Team red = team();
        Answer sent = post(blue.members.get(0), "/social/guild/challenges", "{'guildId': " + red.guildId + ", 'playersPerSide': 5}");
        assertThat(sent.getStatus()).as(sent.getBody().toString()).isEqualTo(200);
        long challengeId = sent.at("challengeId").asLong();
        assertThat(sent.text("status")).isEqualTo("OPEN");
        assertThat(sent.at("to.guildId").asLong()).isEqualTo(red.guildId);
        assertThat(post(blue.members.get(0), "/social/guild/challenges", "{'guildId': " + red.guildId + ", 'playersPerSide': 5}")
                .errorCode()).isEqualTo("GUILD_CHALLENGE_OPEN");
        assertThat(post(blue.members.get(0), "/social/guild/challenges", "{'guildId': " + blue.guildId + ", 'playersPerSide': 5}")
                .errorCode()).isEqualTo("GUILD_CHALLENGE_SELF");
        assertThat(post(blue.members.get(0), "/social/guild/challenges", "{'guildId': " + red.guildId + ", 'playersPerSide': 7}")
                .getStatus()).isEqualTo(400);
        assertThat(post(blue.members.get(1), "/social/guild/challenges", "{'guildId': " + red.guildId + ", 'playersPerSide': 10}")
                .errorCode()).as("a member").isEqualTo("GUILD_NOT_ALLOWED");
        JsonNode mine = get(red.members.get(0), "/social/guild/challenges").getBody();
        assertThat(mine).anyMatch(c -> c.get("challengeId").asLong() == challengeId);

        nodes.node(2).refusals.add("NODE_FULL");
        Store store = new Store(blue, red, challengeId);
        assertThatThrownBy(() -> play.playGuildMatch(Mode.GUILD_WAR, starters(blue, red), versions(starters(blue, red)), store))
                .hasMessageContaining("No game-server");
        assertThat(challengeStatus(challengeId)).isEqualTo("ACCEPTED");
        matches.notStarted(store.stored, true);
        assertThat(challengeStatus(challengeId)).as("no room: it may be accepted again").isEqualTo("OPEN");
        assertThatThrownBy(() -> start(red, blue, challengeId)).as("the wrong way round").hasMessageContaining("challenge");

        PlayService.GuildRoom room = start(blue, red, challengeId);
        assertThat(nodes.node(2).lineups.get(1).isFriendly()).isTrue();
        assertThat(challengeStatus(challengeId)).isEqualTo("ACCEPTED");
        assertThatThrownBy(() -> matches.create(Mode.GUILD_WAR, Arrays.asList(blue.side(), red.side()), challengeId))
                .as("accepted, and both guilds play it").hasMessageContaining("plays a guild match already");
        assertDone(events(result(UUID.randomUUID(), room.getGuildMatchId(), 2, "GOAL", part(red.members.get(0), 2, 8, 300),
                part(blue.members.get(0), 1, 1, 300))));
        assertThat(status(room.getGuildMatchId())).isEqualTo("FINISHED");
        assertThatThrownBy(() -> matches.create(Mode.GUILD_WAR, Arrays.asList(blue.side(), red.side()), challengeId))
                .as("its match is over, and the challenge can't start a second one").isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo("GUILD_CHALLENGE_GONE"));
        assertThat(rating(blue)).as("friendly: no rating, points, treasury or exp").isNull();
        assertThat(weekPoints(red)).isZero();
        assertThat(treasury(red)).isZero();
        assertThat(exp(red)).isZero();
        assertThat(get(ADMIN, "/admin/lobby/guilds/{id}/challenges", red.guildId).getBody().get(0).get("guildMatchId").asLong())
                .isEqualTo(room.getGuildMatchId());

        Answer other = post(red.members.get(0), "/social/guild/challenges", "{'guildId': " + blue.guildId + ", 'playersPerSide': 10}");
        long otherId = other.at("challengeId").asLong();
        assertThat(post(red.members.get(0), "/social/guild/challenges/{id}/decline", null, otherId).errorCode())
                .as("only the challenged guild declines").isEqualTo("GUILD_CHALLENGE_GONE");
        assertThat(post(blue.members.get(0), "/social/guild/challenges/{id}/decline", null, otherId).text("status")).isEqualTo("DECLINED");
        long third = post(red.members.get(0), "/social/guild/challenges", "{'guildId': " + blue.guildId + ", 'playersPerSide': 5}")
                .at("challengeId").asLong();
        assertThat(post(red.members.get(0), "/social/guild/challenges/{id}/cancel", null, third).text("status")).isEqualTo("CANCELLED");
        long fourth = post(red.members.get(0), "/social/guild/challenges", "{'guildId': " + blue.guildId + ", 'playersPerSide': 5}")
                .at("challengeId").asLong();
        clock.goForward(Duration.ofMinutes(11));
        challenges.expire();
        assertThat(challengeStatus(fourth)).isEqualTo("EXPIRED");

        String again = "{'guildId': " + blue.guildId + ", 'playersPerSide': 5}";
        for (int i = 4; i <= GuildWarSettings.MAX_CHALLENGES_PER_HOUR; i++) { // red sent 3 in this hour already
            long next = post(red.members.get(0), "/social/guild/challenges", again).at("challengeId").asLong();
            assertThat(post(red.members.get(0), "/social/guild/challenges/{id}/cancel", null, next).text("status")).isEqualTo("CANCELLED");
        }
        Answer tooMany = post(red.members.get(0), "/social/guild/challenges", again);
        assertThat(tooMany.errorCode()).isEqualTo("GUILD_CHALLENGE_LIMIT");
        assertThat(tooMany.getBody().toString()).contains("an hour");
        clock.goForward(Duration.ofHours(1));
        assertThat(post(red.members.get(0), "/social/guild/challenges", again).getStatus()).isEqualTo(200);
    }

    @Test
    void aChallengeAtATimeIsAgreedThenStartedFromFiveMinutesBeforeItsTimeToTenAfterAndRemindsBothGuildsOnce() throws Exception {
        Team blue = team();
        Team red = team();
        long lead = blue.members.get(0);
        long redLead = red.members.get(0);
        String toRed = "{'guildId': " + red.guildId + ", 'playersPerSide': 5";
        Instant minute = clock.instant().truncatedTo(ChronoUnit.MINUTES);
        Instant at = minute.plus(Duration.ofHours(1));
        assertThat(post(lead, "/social/guild/challenges", toRed + ", 'startsAt': '" + at.plusSeconds(30) + "'}").errorCode())
                .as("on a full minute").isEqualTo("VALIDATION_FAILED");
        assertThat(post(lead, "/social/guild/challenges", toRed + ", 'startsAt': '" + minute.plus(Duration.ofMinutes(10)) + "'}")
                .errorCode()).as("15 min ahead at least").isEqualTo("VALIDATION_FAILED");
        assertThat(post(lead, "/social/guild/challenges", toRed + ", 'startsAt': '" + minute.plus(Duration.ofDays(8)) + "'}")
                .errorCode()).as("7 days at most").isEqualTo("VALIDATION_FAILED");
        assertThat(post(lead, "/social/guild/challenges", toRed + ", 'ruleSet': 'CLASH'}").getBody().toString())
                .contains("KILLS or DOMINATION");
        assertThat(post(lead, "/social/guild/challenges", toRed + ", 'statPolicy': 'FAIR'}").getBody().toString())
                .contains("NORMAL or EQUAL");

        Answer sent = post(lead, "/social/guild/challenges", toRed + ", 'ruleSet': 'DOMINATION', 'startsAt': '" + at + "'}");
        assertThat(sent.getStatus()).as(sent.getBody().toString()).isEqualTo(200);
        long id = sent.at("challengeId").asLong();
        assertThat(sent.text("ruleSet")).isEqualTo("DOMINATION");
        assertThat(sent.text("statPolicy")).isEqualTo("NORMAL");
        assertThat(Instant.parse(sent.text("startsAt"))).isEqualTo(at);
        assertThat(Instant.parse(sent.text("expiresAt"))).as("answered before its time").isEqualTo(at);
        assertThat(code(() -> challenges.playableTo(id, red.guildId))).as("agreed first").isEqualTo("GUILD_CHALLENGE_NOT_YET");
        assertThat(post(redLead, "/social/guild/challenges/{id}/cancel", null, id).errorCode()).as("open: only who challenged")
                .isEqualTo("GUILD_CHALLENGE_GONE");
        Team green = team();
        Instant earliest = clock.instant().plus(GuildWarSettings.SCHEDULE_FROM).truncatedTo(ChronoUnit.MINUTES);
        long soonest = post(lead, "/social/guild/challenges", "{'guildId': " + green.guildId + ", 'playersPerSide': 5, 'startsAt': '"
                + earliest + "'}").at("challengeId").asLong();
        assertThat(challengeStatus(soonest)).as("the minute of now + 15 min").isEqualTo("OPEN");
        assertThat(post(lead, "/social/guild/challenges/{id}/cancel", null, soonest).text("status")).isEqualTo("CANCELLED");
        assertThat(post(lead, "/social/guild/challenges/{id}/agree", null, id).errorCode()).as("the challenged guild agrees")
                .isEqualTo("GUILD_CHALLENGE_GONE");
        assertThat(post(red.members.get(1), "/social/guild/challenges/{id}/agree", null, id).errorCode()).isEqualTo("GUILD_NOT_ALLOWED");
        Answer agreed = post(redLead, "/social/guild/challenges/{id}/agree", null, id);
        assertThat(agreed.text("status")).as(agreed.getBody().toString()).isEqualTo("AGREED");
        assertThat(Instant.parse(agreed.text("expiresAt"))).as("started by then").isEqualTo(at.plus(Duration.ofMinutes(10)));
        assertThat(post(lead, "/social/guild/challenges", toRed + "}").errorCode()).as("an agreed one counts")
                .isEqualTo("GUILD_CHALLENGE_OPEN");
        assertThat(get(blue.members.get(3), "/social/guild/challenges").getBody()).anyMatch(c -> c.get("challengeId").asLong() == id);
        long now = post(redLead, "/social/guild/challenges", "{'guildId': " + blue.guildId + ", 'playersPerSide': 5}").at("challengeId")
                .asLong();
        assertThat(post(lead, "/social/guild/challenges/{id}/agree", null, now).errorCode()).isEqualTo("GUILD_CHALLENGE_NOW");
        assertThat(post(redLead, "/social/guild/challenges/{id}/cancel", null, now).text("status")).isEqualTo("CANCELLED");

        assertThat(code(() -> challenges.playableTo(id, red.guildId))).isEqualTo("GUILD_CHALLENGE_NOT_YET");
        assertThatThrownBy(() -> start(blue, red, id)).hasMessageContaining("challenge");
        challenges.remind();
        assertThat(remindedAt(id)).as("not yet").isNull();
        clock.goForward(Duration.between(clock.instant(), at.minus(GuildChallenge.PLAY_BEFORE)).plusSeconds(1));
        challenges.remind();
        String reminded = remindedAt(id);
        assertThat(reminded).isNotNull();
        challenges.remind();
        assertThat(remindedAt(id)).as("once").isEqualTo(reminded);
        assertThat(challenges.playableTo(id, red.guildId).getStatus()).isEqualTo(GuildChallengeStatus.AGREED);

        nodes.node(2).refusals.add("NODE_FULL");
        Store store = new Store(blue, red, id);
        assertThatThrownBy(() -> play.playGuildMatch(Mode.GUILD_WAR, starters(blue, red), versions(starters(blue, red)), store))
                .hasMessageContaining("No game-server");
        matches.notStarted(store.stored, true);
        assertThat(challengeStatus(id)).as("no room: agreed again").isEqualTo("AGREED");
        PlayService.GuildRoom room = start(blue, red, id);
        NodeApi.Lineup lineup = nodes.node(2).lineups.get(nodes.node(2).lineups.size() - 1);
        assertThat(lineup.getRuleSet()).isEqualTo(RuleSet.DOMINATION);
        assertThat(lineup.isFriendly()).isTrue();
        assertThat(challengeStatus(id)).isEqualTo("ACCEPTED");
        JsonNode details = get(ADMIN, "/admin/lobby/guild-matches/{id}", room.getGuildMatchId()).getBody();
        assertThat(details.get("ruleSet").asText()).isEqualTo("DOMINATION");
        assertThat(details.get("statPolicy").asText()).isEqualTo("NORMAL");
        assertThat(get(lead, "/social/guild/matches").at("items.0.ruleSet").asText()).isEqualTo("DOMINATION");

        Instant later = clock.instant().truncatedTo(ChronoUnit.MINUTES).plus(Duration.ofHours(2));
        String toBlue = "{'guildId': " + blue.guildId + ", 'playersPerSide': 5, 'startsAt': '" + later + "'}";
        long off = post(redLead, "/social/guild/challenges", toBlue).at("challengeId").asLong();
        assertThat(post(lead, "/social/guild/challenges/{id}/agree", null, off).text("status")).isEqualTo("AGREED");
        assertThat(post(lead, "/social/guild/challenges/{id}/cancel", null, off).text("status")).as("either guild calls it off")
                .isEqualTo("CANCELLED");
        long late = post(redLead, "/social/guild/challenges", toBlue).at("challengeId").asLong();
        assertThat(post(lead, "/social/guild/challenges/{id}/agree", null, late).text("status")).isEqualTo("AGREED");
        clock.goForward(Duration.between(clock.instant(), later));
        assertThat(post(redLead, "/social/guild/challenges/{id}/cancel", null, late).errorCode()).as("not from its time on")
                .isEqualTo("GUILD_CHALLENGE_GONE");
        clock.goForward(GuildChallenge.PLAY_AFTER);
        assertThat(code(() -> challenges.playableTo(late, blue.guildId))).as("10 min after its time").isEqualTo("GUILD_CHALLENGE_GONE");
        challenges.expire();
        assertThat(challengeStatus(late)).as("not started").isEqualTo("EXPIRED");

        Instant before = clock.instant();
        String inTwoDays = "{'guildId': " + blue.guildId + ", 'playersPerSide': 5, 'startsAt': '"
                + before.truncatedTo(ChronoUnit.MINUTES).plus(Duration.ofDays(2)) + "'}";
        Answer far = post(redLead, "/social/guild/challenges", inTwoDays);
        assertThat(Instant.parse(far.text("expiresAt"))).as("answered within 24 h")
                .isBetween(before.plus(GuildWarSettings.AGREE_WITHIN), clock.instant().plus(GuildWarSettings.AGREE_WITHIN));
        clock.goForward(GuildWarSettings.AGREE_WITHIN.plusSeconds(1));
        challenges.expire();
        assertThat(challengeStatus(far.at("challengeId").asLong())).as("nobody agreed").isEqualTo("EXPIRED");

        long toGreen = post(redLead, "/social/guild/challenges", "{'guildId': " + green.guildId + ", 'playersPerSide': 5, 'startsAt': '"
                + clock.instant().truncatedTo(ChronoUnit.MINUTES).plus(Duration.ofHours(3)) + "'}").at("challengeId").asLong();
        assertThat(post(green.members.get(0), "/social/guild/challenges/{id}/agree", null, toGreen).text("status")).isEqualTo("AGREED");
        assertThat(post(ADMIN, "/admin/lobby/guilds/{id}/disband", "{'reason': 'a test'}", green.guildId).getStatus()).isEqualTo(200);
        assertThat(challengeStatus(toGreen)).as("a disbanded guild's challenges end with it").isEqualTo("CANCELLED");
    }

    @Test
    void everyTicketOfAMatchWithEqualStatsHasNoBonusesAndNoItemsAndEveryClass() throws Exception {
        Team blue = team();
        Team red = team();
        long starter = red.members.get(2);
        profiles.equipment.put(starter, Collections.singletonMap("MINE", 3));
        long id = post(blue.members.get(0), "/social/guild/challenges", "{'guildId': " + red.guildId + ", 'playersPerSide': 5,"
                + " 'statPolicy': 'EQUAL'}").at("challengeId").asLong();
        PlayService.GuildRoom room = start(blue, red, id);
        assertThat(nodes.node(2).lineups.get(nodes.node(2).lineups.size() - 1).getRuleSet()).as("KILLS by default")
                .isEqualTo(RuleSet.KILLS);
        for (Long each : starters(blue, red)) {
            assertEqualStats(codec.read(room.getAnswers().get(each).getTicket(), clock.instant()));
        }
        clock.goForward(Duration.ofSeconds(2));
        Answer back = play(starter, "GUILD_WAR", 1);
        assertThat(back.getStatus()).as(back.getBody().toString()).isEqualTo(200);
        assertEqualStats(codec.read(back.text("ticket"), clock.instant()));
        clock.goForward(Duration.ofSeconds(2));
        JoinTicket own = codec.read(play(starter, "FFA", 1).text("ticket"), clock.instant());
        assertThat(own.getRoomId()).as("its own room first").isEqualTo(room.getRoomId());
        assertEqualStats(own);

        assertThat(post(ADMIN, "/admin/lobby/guild-matches/{id}/void", "{'reason': 'a test'}", room.getGuildMatchId()).getStatus())
                .isEqualTo(200);
        clock.goForward(Duration.ofSeconds(2));
        JoinTicket elsewhere = codec.read(play(starter, "FFA", 1).text("ticket"), clock.instant());
        assertThat(elsewhere.getRoomId()).as("the lobby ended the match: its place is kicked").isNotEqualTo(room.getRoomId());
        assertThat(nodes.node(2).kicks).contains(starter + ":DUPLICATE");
        assertThat(elsewhere.getBonusPct().toArray()[0]).as("normal stats").isEqualTo(6.0);
        assertThat(elsewhere.getItems()).containsOnly(org.assertj.core.api.Assertions.entry("MINE", 3));
    }

    private void assertEqualStats(JoinTicket ticket) {
        assertThat(ticket.getBonusPct().toArray()).containsOnly(0.0);
        assertThat(ticket.getItems()).isEmpty();
        assertThat(Long.bitCount(ticket.getClassMask())).as("every class").isEqualTo(gameData.getClasses().all().size());
    }

    private static String code(Runnable call) {
        try {
            call.run();
            return null;
        } catch (ApiException e) {
            return e.getCode();
        }
    }

    private String remindedAt(long challengeId) {
        return db.queryForObject("SELECT reminded_at FROM guild_challenge WHERE id = ?", String.class, challengeId);
    }

    @Test
    void anOpenMatchWithoutAResultIsVoidTenMinutesAfterItsDeadline() throws Exception {
        Team blue = team();
        Team red = team();
        PlayService.GuildRoom room = start(blue, red, null);
        long id = room.getGuildMatchId();
        Instant deadline = matches.details(id).getDeadlineAt();
        assertThat(Duration.between(clock.instant(), deadline)).as("warm-up, time limit, overtime and end screen")
                .isGreaterThan(Duration.ofMinutes(5));
        clock.goForward(Duration.between(clock.instant(), deadline).plus(Duration.ofMinutes(9)));
        matches.endLate();
        assertThat(status(id)).isEqualTo("RESERVED");

        clock.goForward(Duration.ofMinutes(1).plusSeconds(1));
        assertThat(matches.endLate()).isGreaterThanOrEqualTo(1);
        assertThat(status(id)).isEqualTo("VOID");
        assertThat(endReason(id)).isEqualTo("TIMEOUT");
        assertDone(events(result(UUID.randomUUID(), id, 1, "GOAL", part(blue.members.get(0), 1, 5, 300))));
        assertThat(rating(blue)).as("too late").isNull();
    }

    @Test
    void aGuildPlaysOneGuildMatchAtATime() throws Exception {
        Team blue = team();
        Team red = team();
        Team green = team();
        start(blue, red, null);
        assertThatThrownBy(() -> matches.create(Mode.GUILD_WAR, Arrays.asList(green.side(), blue.side()), null))
                .as("its squad was closed while it played, and a new one started").isInstanceOf(GuildWarNotReady.class)
                .hasMessageContaining("plays a guild match already")
                .satisfies(e -> assertThat(((GuildWarNotReady) e).getAccountIds()).isEqualTo(blue.members));
    }

    @Test
    void theSamePairIsRatedUpToItsDailyLimitAndAGuildIsPaidOnlyForItsFirstGuildMatchesOfTheDay() throws Exception {
        Team blue = team();
        Team red = team();
        Team green = team();
        setting("guild-war.rated-per-pair", 1);
        setting("guild-war.paid-matches", 1);
        assertThat(war(blue, red, 1)).isEqualTo("true true");
        assertThat(rating(blue)).isEqualTo("1016 1");
        assertThat(treasury(blue)).isEqualTo(211);

        assertThat(war(blue, red, 1)).as("the second war of the pair today").isEqualTo("false false");
        assertThat(rating(blue)).as("counts for nothing").isEqualTo("1016 1");
        assertThat(weekPoints(blue)).isEqualTo(30);

        assertThat(war(green, blue, 1)).as("another pair").isEqualTo("true true");
        assertThat(rating(green)).as("1,000 against 1,016 wins 17").isEqualTo("1017 1");
        assertThat(rating(blue)).isEqualTo("999 2");
        assertThat(treasury(green)).isEqualTo(211);
        assertThat(treasury(blue)).as("blue had its paid guild match today").isEqualTo(211);
    }

    @Test
    void aForfeitPaysTheWinnerHalfADrawPaysBothAndAVoidResultPaysNobody() throws Exception {
        Team blue = team();
        Team red = team();
        long id = start(blue, red, null).getGuildMatchId();
        List<String> parts = new ArrayList<>();
        for (Long member : blue.members) {
            parts.add(part(member, 1, member.equals(blue.members.get(0)) ? 3 : 0, 60)); // Red didn't come
        }
        assertDone(events(result(UUID.randomUUID(), id, 1, "FORFEIT", parts.toArray(new String[0]))));
        assertThat(status(id)).isEqualTo("FINISHED");
        assertThat(rating(blue)).as("the winner by forfeit gets no rating").isEqualTo("1000 1");
        assertThat(rating(red)).as("the side that didn't come loses it").isEqualTo("984 1");
        assertThat(weekPoints(blue)).as("half of 30").isEqualTo(15);
        assertThat(weekPoints(red)).isZero();
        assertThat(treasury(blue)).as("(5 × 40 + 3 kills) / 2 × 102 %").isEqualTo(103);
        assertThat(treasury(red)).isZero();
        assertThat(exp(blue)).as("2 × (3 + 5 × 10) / 2").isEqualTo(53);
        clock.goForward(Duration.ofSeconds(41));

        Team green = team();
        Team purple = team();
        id = start(green, purple, null).getGuildMatchId();
        parts.clear();
        for (int i = 0; i < 5; i++) {
            parts.add(part(green.members.get(i), 1, i == 0 ? 2 : 0, 300));
            parts.add(part(purple.members.get(i), 2, i == 1 ? 2 : 0, 300));
        }
        assertDone(events(result(UUID.randomUUID(), id, 0, "TIME", parts.toArray(new String[0]))));
        assertThat(rating(green)).as("a draw at 1,000 each").isEqualTo("1000 1");
        assertThat(weekPoints(purple)).isEqualTo(15);
        assertThat(treasury(green)).as("5 × 20 × 102 %").isEqualTo(102);
        assertThat(treasury(purple)).isEqualTo(102);
        assertThat(db.queryForObject("SELECT GROUP_CONCAT(place ORDER BY team) FROM guild_match_side WHERE guild_match_id = ?",
                String.class, id)).isEqualTo("1,1");
        clock.goForward(Duration.ofSeconds(41));

        Team orange = team();
        Team white = team();
        id = start(orange, white, null).getGuildMatchId();
        assertDone(events(result(UUID.randomUUID(), id, 1, "VOID", part(orange.members.get(0), 1, 5, 300))));
        assertThat(status(id)).isEqualTo("VOID");
        assertThat(endReason(id)).isEqualTo("VOID");
        assertThat(rating(orange)).isNull();
        assertThat(treasury(orange)).isZero();
        assertThat(weekPoints(white)).isZero();
    }

    @Test
    void aGuildClashOfFourGetsAClosedRoomAndItsResultScoresAndPaysEachSideByItsPlace() throws Exception {
        Team[] four = {team(), team(), team(), team()};
        PlayService.GuildRoom room = clash(four);

        assertThat(room.getNode().getId()).isEqualTo(2);
        NodeApi.Lineup lineup = nodes.node(2).lineups.get(0);
        assertThat(lineup.isFriendly()).isFalse();
        assertThat(lineup.getSides()).extracting(NodeApi.Side::getTeam, NodeApi.Side::getGuildId).containsExactly(tuple(1, four[0].guildId),
                tuple(2, four[1].guildId), tuple(3, four[2].guildId), tuple(4, four[3].guildId));
        long starter = four[2].members.get(3);
        JoinTicket ticket = codec.read(room.getAnswers().get(starter).getTicket(), clock.instant());
        assertThat(ticket.getMode().name()).isEqualTo("GUILD_CLASH");
        assertThat(ticket.getGuildId()).isEqualTo(four[2].guildId);
        long id = room.getGuildMatchId();
        JsonNode details = get(ADMIN, "/admin/lobby/guild-matches/{id}", id).getBody();
        assertThat(details.get("kind").asText()).isEqualTo("CLASH");
        assertThat(details.get("rated").asBoolean()).as("a clash is never rated").isFalse();
        assertThat(details.get("paid").asBoolean()).isTrue();
        assertThat(details.get("players")).hasSize(20);
        assertThat(db.queryForObject("SELECT rule_set FROM guild_match WHERE id = ?", String.class, id)).isEqualTo("CLASH");
        clock.goForward(Duration.ofSeconds(2));
        Answer back = play(starter, "GUILD_CLASH", 1);
        assertThat(back.getStatus()).as(back.getBody().toString()).isEqualTo(200);
        assertThat(codec.read(back.text("ticket"), clock.instant()).getRoomId()).isEqualTo(room.getRoomId());
        clock.goForward(Duration.ofSeconds(2));
        assertThat(play(starter, "GUILD_WAR", 1).errorCode()).as("only the mode of its match").isEqualTo("PLAY_MODE_CLOSED");

        List<String> parts = new ArrayList<>();
        int[] places = {2, 3, 1, 4};
        int[] points = {60, 40, 100, 10};
        int[] kills = {3, 0, 6, 1};
        for (int t = 0; t < 4; t++) {
            for (int i = 0; i < (t == 3 ? 2 : 5); i++) { // two of Purple came
                parts.add(part(four[t].members.get(i), t + 1, i == 0 ? kills[t] : 0, 300, places[t], points[t]));
            }
        }
        UUID matchId = UUID.randomUUID();
        String result = clashResult(matchId, id, 3, "GOAL", parts.toArray(new String[0]));
        assertDone(events(result));

        assertThat(status(id)).isEqualTo("FINISHED");
        assertThat(db.queryForObject("SELECT GROUP_CONCAT(CONCAT(team, ':', score, ':', place, ':', treasury_reward) ORDER BY team)"
                + " FROM guild_match_side WHERE guild_match_id = ?", String.class, id))
                .as("blue gems: 20, 10, 40, 0 per starter who played").isEqualTo("1:60:2:102,2:40:3:51,3:100:1:204,4:10:4:0");
        assertThat(Arrays.stream(four).mapToLong(this::weekPoints).toArray()).containsExactly(12, 6, 20, 2);
        assertThat(Arrays.stream(four).mapToLong(this::treasury).toArray()).as("× 102 %").containsExactly(102, 51, 204, 0);
        assertThat(Arrays.stream(four).mapToLong(this::exp).toArray()).as("2 × the kills, and 2 × 5 × 10 for the winner's starters")
                .containsExactly(6, 0, 112, 2);
        assertThat(Arrays.stream(four).map(this::rating)).as("no rating").containsOnlyNulls();
        assertThat(Arrays.stream(four).mapToLong(this::weekWars).toArray()).as("not a ranked war").containsOnly(0);
        JsonNode week = get(four[0].members.get(1), "/social/guild-boards?board=week").getBody();
        assertThat(entry(week, four[2].guildId).get("value").asLong()).isEqualTo(20);
        assertThat(entry(week, four[2].guildId).get("rankedWars").asInt()).isZero();
        assertThat(db.queryForObject("SELECT GROUP_CONCAT(CONCAT(matches, ':', wins) ORDER BY guild_id) FROM guild_stats WHERE guild_id"
                + " IN (?, ?, ?, ?)", String.class, four[0].guildId, four[1].guildId, four[2].guildId, four[3].guildId))
                .isEqualTo("1:0,1:0,1:1,1:0");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM guild_match_player WHERE guild_match_id = ? AND played", Long.class, id))
                .isEqualTo(17);

        assertDone(events(result.replace("'eventId': '" + matchId, "'eventId': '" + UUID.randomUUID())));
        assertThat(treasury(four[2])).as("a second result changes nothing").isEqualTo(204);
        JsonNode mine = get(four[3].members.get(4), "/social/guild/matches").getBody();
        assertThat(mine.at("/items/0/kind").asText()).isEqualTo("CLASH");
        assertThat(mine.at("/items/0/sides/2/place").asInt()).isEqualTo(1);
        assertThat(mine.at("/items/0/sides/2/score").asInt()).isEqualTo(100);
        clock.goForward(Duration.ofSeconds(2));
        assertThat(play(starter, "GUILD_CLASH", 1).errorCode()).as("the match is over").isEqualTo("PLAY_MODE_CLOSED");

        assertThatThrownBy(() -> matches.create(Mode.GUILD_CLASH, Arrays.asList(four[0].side(), four[1].side()), null))
                .as("3 or 4 sides").isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> matches.create(Mode.GUILD_CLASH, Arrays.asList(four[0].side(), four[1].side(), four[2].side()), 1L))
                .as("no clash challenges").isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> play.playGuildMatch(Mode.TEAMS4, starters(four), versions(starters(four)), new Store(Mode.TEAMS4,
                null, four))).as("only a closed mode").isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aClashForfeitPaysTheWinnerHalfADrawSharesTheFirstPlaceAndAResultWithoutPlacesPutsTheWinnerFirst() throws Exception {
        Team[] three = {team(), team(), team()};
        long id = clash(three).getGuildMatchId();
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < 5; i++) { // Green didn't come, Blue gave up: Red wins
            parts.add(part(three[0].members.get(i), 1, i == 0 ? 2 : 0, 120, 2, 20));
            parts.add(part(three[1].members.get(i), 2, i == 0 ? 4 : 0, 120, 1, 30));
        }
        assertDone(events(clashResult(UUID.randomUUID(), id, 2, "FORFEIT", parts.toArray(new String[0]))));
        assertThat(db.queryForObject("SELECT GROUP_CONCAT(CONCAT(team, ':', score, ':', place, ':', treasury_reward) ORDER BY team)"
                + " FROM guild_match_side WHERE guild_match_id = ?", String.class, id)).as("Green after the sides that came")
                .isEqualTo("1:20:2:0,2:30:1:102,3:0:3:0");
        assertThat(Arrays.stream(three).mapToLong(this::weekPoints).toArray()).as("half of 20 for the winner, nothing for the others")
                .containsExactly(0, 10, 0);
        assertThat(Arrays.stream(three).mapToLong(this::treasury).toArray()).as("5 × 40 / 2 × 102 %").containsExactly(0, 102, 0);
        assertThat(Arrays.stream(three).mapToLong(this::exp).toArray()).as("2 × (4 + 5 × 10) / 2; Blue its kills")
                .containsExactly(4, 54, 0);
        assertThat(db.queryForObject("SELECT matches FROM guild_stats WHERE guild_id = ?", Long.class, three[2].guildId))
                .as("only the match in its stats").isEqualTo(1);
        clock.goForward(Duration.ofSeconds(41));

        setting("guild-war.paid-matches", 1);
        Team[] draw = {three[1], team(), team()};
        id = clash(draw).getGuildMatchId();
        parts.clear();
        int[] places = {1, 1, 3};
        for (int t = 0; t < 3; t++) {
            for (Long member : draw[t].members) {
                parts.add(part(member, t + 1, 0, 600, places[t], t < 2 ? 70 : 40));
            }
        }
        assertDone(events(clashResult(UUID.randomUUID(), id, 0, "TIME", parts.toArray(new String[0]))));
        assertThat(db.queryForObject("SELECT GROUP_CONCAT(CONCAT(team, ':', score, ':', place, ':', treasury_reward) ORDER BY team)"
                + " FROM guild_match_side WHERE guild_match_id = ?", String.class, id)).as("a draw: two share the 1st place")
                .isEqualTo("1:70:1:0,2:70:1:204,3:40:3:51");
        assertThat(Arrays.stream(draw).mapToLong(this::weekPoints).toArray()).as("Red had 10 from the forfeit")
                .containsExactly(30, 20, 6);
        assertThat(treasury(draw[0])).as("Red had its paid guild match today").isEqualTo(102);
        assertThat(exp(draw[1])).as("no kills, nobody won").isZero();
        clock.goForward(Duration.ofSeconds(41));
        setting("guild-war.paid-matches", 10);

        Team[] old = {team(), team(), team()};
        id = clash(old).getGuildMatchId();
        parts.clear();
        for (int t = 0; t < 3; t++) {
            for (Long member : old[t].members) {
                parts.add(part(member, t + 1, 0, 300)); // from a ranking before step 4h: no places
            }
        }
        assertDone(events(clashResult(UUID.randomUUID(), id, 1, "GOAL", parts.toArray(new String[0]))));
        assertThat(db.queryForObject("SELECT GROUP_CONCAT(CONCAT(team, ':', score, ':', place) ORDER BY team) FROM guild_match_side"
                + " WHERE guild_match_id = ?", String.class, id)).isEqualTo("1:0:1,2:0:2,3:0:2");
        assertThat(Arrays.stream(old).mapToLong(this::weekPoints).toArray()).containsExactly(20, 12, 12);
        assertThat(Arrays.stream(old).mapToLong(this::treasury).toArray()).containsExactly(204, 102, 102);
    }

    // ---------------------------------------------------------------- helpers

    /** A ranked war that ends by GOAL, every starter played and Blue's leader killed 7. @return "rated paid" */
    @Test
    void aSeasonRowGetsThePointsTheWarsWithoutForfeitAndTheLastRatingAndAnOldRatingCountsHalfwayBackPerSeason() throws Exception {
        int season = seasons.number(gameDay.today());
        assertThat(season).as("the seed's first day, 2026-12-21, is before today").isPositive();
        Team blue = team();
        Team red = team();
        assertThat(war(blue, red, 1)).isEqualTo("true true");
        assertThat(seasonRow(blue, season)).isEqualTo("30 1 1016");
        assertThat(seasonRow(red, season)).isEqualTo("5 1 984");
        long id = start(blue, red, null).getGuildMatchId();
        assertDone(events(result(UUID.randomUUID(), id, 1, "FORFEIT", blue.members.stream().map(m -> part(m, 1, 0, 60))
                .toArray(String[]::new))));
        clock.goForward(Duration.ofSeconds(41));
        assertThat(seasonRow(blue, season)).as("half of 30; not a ranked war of the season, the rating stays").isEqualTo("45 1 1016");
        assertThat(seasonRow(red, season)).as("the rating after the forfeit").isEqualTo("5 1 " + stored(red).split(" ")[0]);
        assertThat(rating(red)).as("the rating board counts every rated war").endsWith(" 2");
        assertThat(weekWars(blue)).isEqualTo(1);
        JsonNode board = get(blue.members.get(1), "/social/guild-boards?board=season-points").getBody();
        assertThat(board.get("periodKey").asText()).isEqualTo("S" + season);
        assertThat(entry(board, blue.guildId).get("value").asLong()).isEqualTo(45);
        assertThat(entry(board, blue.guildId).get("rankedWars").asInt()).isEqualTo(1);
        assertThat(entry(board, blue.guildId).get("tier").asText()).isEqualTo("BRONZE");

        Team high = team();
        Team sunk = team();
        Team fresh = team();
        storedRating(high, 1601, season);
        storedRating(sunk, 899, season);
        storedRating(fresh, 1200, 0); // of step 4g, before the seasons: it counts as a rating of season 1
        try {
            firstDay(SEED_FIRST_DAY.minusDays(28)); // a season later
            assertThat(ratingBoard(high)).as("1000 + 601 / 2").isEqualTo("1300 GOLD");
            assertThat(ratingBoard(sunk)).as("1000 - 101 / 2, cut toward 0").isEqualTo("950 BRONZE");
            int freshThen = GuildRatings.effective(1200, 0, season + 1);
            assertThat(ratingBoard(fresh)).as("1200 / 2 per season after season 1").isEqualTo(freshThen + " " + GuildTier.of(freshThen));
            JsonNode mine = get(high.members.get(2), "/social/guild").getBody();
            assertThat(mine.at("/war/rating").asInt()).isEqualTo(1300);
            assertThat(mine.at("/war/tier").asText()).isEqualTo("GOLD");
            assertThat(mine.at("/war/rankedWars").asInt()).isEqualTo(1);
            assertThat(get(ADMIN, "/admin/lobby/guilds/{id}", high.guildId).getBody().at("/war/rating").asInt()).isEqualTo(1300);

            war(high, fresh, 1);
            assertThat(db.queryForObject("SELECT GROUP_CONCAT(rating_before ORDER BY team) FROM guild_match_side WHERE guild_match_id ="
                    + " (SELECT MAX(guild_match_id) FROM guild_match_side WHERE guild_id = ?)", String.class, high.guildId))
                    .as("the war starts from the ratings of its season").isEqualTo("1300," + freshThen);
            String highNow = stored(high);
            assertThat(highNow).as("rating and season").endsWith(" " + (season + 1));
            int highRating = Integer.parseInt(highNow.split(" ")[0]);
            assertThat(highRating).isGreaterThan(1300).isLessThan(1316);
            assertThat(seasonRow(high, season + 1)).isEqualTo("30 1 " + highRating);

            firstDay(SEED_FIRST_DAY.minusDays(56)); // two seasons after the stored ones
            assertThat(ratingBoard(sunk)).as("1000 - 101 / 4").isEqualTo("975 BRONZE");
            assertThat(ratingBoard(high)).as("once halfway back from its last war").isEqualTo((1000 + (highRating - 1000) / 2) + " "
                    + GuildTier.of(1000 + (highRating - 1000) / 2));
            int freshNow = 1000 + (Integer.parseInt(stored(fresh).split(" ")[0]) - 1000) / 2;
            assertThat(ratingBoard(fresh)).as("it lost: a rating of the last season now")
                    .isEqualTo(freshNow + " " + GuildTier.of(freshNow));

            firstDay(LocalDate.parse("2099-01-05")); // before the first season
            JsonNode none = get(blue.members.get(1), "/social/guild-boards?board=season-points").getBody();
            assertThat(none.get("periodKey").isNull()).isTrue();
            assertThat(none.get("entries")).isEmpty();
            assertThat(ratingBoard(sunk)).as("season 0: as stored").isEqualTo("899 BRONZE");
        } finally {
            firstDay(SEED_FIRST_DAY);
        }
        Answer tuesday = put(ADMIN, "/admin/lobby/settings/season.first-day", "{'value': '2026-12-22', 'reason': 'only a test'}");
        assertThat(tuesday.errorCode()).isEqualTo("SETTING_WRONG_VALUE");
        assertThat(tuesday.text("error.message")).contains("Monday");
        Answer moved = put(ADMIN, "/admin/lobby/settings/season.first-day", "{'value': '2026-11-23', 'reason': 'only a test'}");
        assertThat(moved.text("error.message")).contains("has a season already");
        assertThat(put(ADMIN, "/admin/lobby/settings/season.first-day", "{'value': '2026-12-21', 'reason': 'the same day'}").getStatus())
                .isEqualTo(200);
    }

    private String war(Team blue, Team red, int winner) throws Exception {
        long id = start(blue, red, null).getGuildMatchId();
        List<String> parts = new ArrayList<>();
        for (Long member : blue.members) {
            parts.add(part(member, 1, member.equals(blue.members.get(0)) ? 7 : 0, 300));
        }
        for (Long member : red.members) {
            parts.add(part(member, 2, 0, 300));
        }
        assertDone(events(result(UUID.randomUUID(), id, winner, "GOAL", parts.toArray(new String[0]))));
        clock.goForward(Duration.ofSeconds(41)); // the tickets are old: the starters have no place any more
        return db.queryForObject("SELECT CONCAT(IF(rated, 'true', 'false'), ' ', IF(paid, 'true', 'false')) FROM guild_match"
                + " WHERE id = ?", String.class, id);
    }

    private PlayService.GuildRoom start(Team blue, Team red, Long challengeId) {
        List<Long> starters = starters(blue, red);
        return play.playGuildMatch(Mode.GUILD_WAR, starters, versions(starters), new Store(blue, red, challengeId));
    }

    /** A Guild Clash of the teams in this order. */
    private PlayService.GuildRoom clash(Team... teams) {
        List<Long> starters = starters(teams);
        return play.playGuildMatch(Mode.GUILD_CLASH, starters, versions(starters), new Store(Mode.GUILD_CLASH, null, teams));
    }

    /** As SquadService stores the guild match and marks its room; {@code stored} is its id. */
    private class Store implements PlayService.GuildMatchStore {
        final Mode mode;
        final Long challengeId;
        final List<Team> teams;
        long stored;

        Store(Team blue, Team red, Long challengeId) {
            this(Mode.GUILD_WAR, challengeId, blue, red);
        }

        Store(Mode mode, Long challengeId, Team... teams) {
            this.mode = mode;
            this.challengeId = challengeId;
            this.teams = Arrays.asList(teams);
        }

        @Override
        public GuildMatches.Created store() {
            GuildMatches.Created created = matches.create(mode, teams.stream().map(Team::side).collect(Collectors.toList()), challengeId);
            stored = created.getGuildMatchId();
            return created;
        }

        @Override
        public boolean opened(long guildMatchId, GameNode node, String roomId) {
            return matches.reserved(guildMatchId, node.getId(), roomId);
        }
    }

    private static List<Long> starters(Team... teams) {
        List<Long> all = new ArrayList<>();
        for (Team team : teams) {
            all.addAll(team.members);
        }
        return all;
    }

    private static Map<Long, Integer> versions(List<Long> accounts) {
        Map<Long, Integer> versions = new HashMap<>();
        for (Long account : accounts) {
            versions.put(account, 1);
        }
        return versions;
    }

    private static JsonNode entry(JsonNode board, long guildId) {
        for (JsonNode e : board.get("entries")) {
            if (e.at("/guild/guildId").asLong() == guildId) {
                return e;
            }
        }
        throw new AssertionError("guild " + guildId + " is not on " + board);
    }

    private String status(long guildMatchId) {
        return db.queryForObject("SELECT status FROM guild_match WHERE id = ?", String.class, guildMatchId);
    }

    private String endReason(long guildMatchId) {
        return db.queryForObject("SELECT end_reason FROM guild_match WHERE id = ?", String.class, guildMatchId);
    }

    private String challengeStatus(long challengeId) {
        return db.queryForObject("SELECT status FROM guild_challenge WHERE id = ?", String.class, challengeId);
    }

    private long count() {
        return db.queryForObject("SELECT COUNT(*) FROM guild_match", Long.class);
    }

    /** "rating rankedWars", or null before the first rated war. */
    private String rating(Team team) {
        return db.queryForList("SELECT CONCAT(rating, ' ', ranked_wars) FROM guild_stats WHERE guild_id = ? AND ranked_wars > 0",
                String.class, team.guildId).stream().findFirst().orElse(null);
    }

    /** "points rankedWars rating" of the guild's row of a season. */
    private String seasonRow(Team team, int season) {
        return db.queryForObject("SELECT CONCAT(points, ' ', ranked_wars, ' ', IFNULL(rating, '-')) FROM guild_points WHERE guild_id = ?"
                + " AND period_key = ?", String.class, team.guildId, "S" + season);
    }

    /** "rating ratingSeason" as stored. */
    private String stored(Team team) {
        return db.queryForObject("SELECT CONCAT(rating, ' ', rating_season) FROM guild_stats WHERE guild_id = ?", String.class,
                team.guildId);
    }

    /** A guild with one rated war and this rating of this season. */
    private void storedRating(Team team, int rating, int season) {
        db.update("INSERT INTO guild_stats (guild_id, matches, wins, kills, play_seconds, rating, rating_season, ranked_wars)"
                + " VALUES (?, 1, 0, 0, 0, ?, ?, 1)", team.guildId, rating, season);
    }

    /** The lobby's season.first-day, past its check (the test data has seasons). */
    private void firstDay(LocalDate day) {
        db.update("UPDATE setting SET value = ? WHERE name = 'season.first-day'", "\"" + day + "\"");
        settings.readAgain();
        clock.goForward(Duration.ofSeconds(31)); // fresh boards
    }

    /** "value tier" of the guild on the rating board. */
    private String ratingBoard(Team team) throws Exception {
        JsonNode e = entry(get(team.members.get(0), "/social/guild-boards?board=rating").getBody(), team.guildId);
        return e.get("value").asLong() + " " + e.get("tier").asText();
    }

    private long weekPoints(Team team) {
        return db.queryForList("SELECT points FROM guild_points WHERE guild_id = ? AND period_key LIKE '____-W__'", Long.class,
                team.guildId).stream().findFirst().orElse(0L);
    }

    /** The ranked wars of the guild on its week row. */
    private long weekWars(Team team) {
        return db.queryForList("SELECT ranked_wars FROM guild_points WHERE guild_id = ? AND period_key LIKE '____-W__'", Long.class,
                team.guildId).stream().findFirst().orElse(0L);
    }

    private long treasury(Team team) {
        return db.queryForObject("SELECT treasury_blue FROM guild WHERE id = ?", Long.class, team.guildId);
    }

    private long exp(Team team) {
        return db.queryForObject("SELECT exp FROM guild WHERE id = ?", Long.class, team.guildId);
    }

    private void longAgo(long... accounts) {
        for (long account : accounts) {
            db.update("UPDATE guild_member SET joined_at = ? WHERE account_id = ?", LONG_AGO, account);
        }
    }

    /** A new guild with its leader and four members, all members since long ago. */
    private Team team() throws Exception {
        long leader = player();
        db.update("UPDATE player_card SET level = 10 WHERE account_id = ?", leader);
        String tag = "W" + NEXT_TAG.incrementAndGet();
        Answer created = post(leader, "/social/guilds", "{'name': 'Guild " + tag + "', 'tag': '" + tag + "', 'joinPolicy': 'OPEN'}");
        assertThat(created.getStatus()).as(created.getBody().toString()).isEqualTo(200);
        long guildId = created.at("guild.guildId").asLong();
        List<Long> members = new ArrayList<>(Arrays.asList(leader));
        for (int i = 0; i < 4; i++) {
            long account = player();
            Answer joined = post(account, "/social/guilds/{id}/join-requests", null, guildId);
            assertThat(joined.at("joined").asBoolean()).as(joined.getBody().toString()).isTrue();
            members.add(account);
        }
        for (Long member : members) {
            longAgo(member);
        }
        return new Team(guildId, members);
    }

    private static String part(long account, int team, int kills, int seconds) {
        return "{'accountId': " + account + ", 'team': " + team + ", 'guildId': null, 'won': null, 'qualified': true, 'kills': " + kills
                + ", 'seconds': " + seconds + "}";
    }

    /** A final life of a Guild Clash with the place and the points of its side. */
    private static String part(long account, int team, int kills, int seconds, int place, int teamScore) {
        return part(account, team, kills, seconds).replace("}", ", 'place': " + place + ", 'teamScore': " + teamScore + "}");
    }

    private String clashResult(UUID matchId, long guildMatchId, int winner, String reason, String... participants) {
        return result(matchId, guildMatchId, winner, reason, participants).replace("'mode': 'GUILD_WAR'", "'mode': 'GUILD_CLASH'");
    }

    /** MatchRecorded of ranking for a guild match, ended now. */
    private String result(UUID matchId, long guildMatchId, int winner, String reason, String... participants) {
        String now = clock.instant().toString();
        return "{'eventId': '" + matchId + "', 'type': 'MatchRecorded', 'aggregateId': 1, 'occurredAt': '" + now + "', 'payload':"
                + " {'matchId': '" + matchId + "', 'mode': 'GUILD_WAR', 'endedAt': '" + now + "', 'endReason': '" + reason
                + "', 'winner': " + winner + ", 'participants': [" + String.join(",", participants) + "], 'guildMatchId': "
                + guildMatchId + "}}";
    }
}
