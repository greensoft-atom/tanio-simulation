package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.error.ApiException;
import io.tanio.game.ticket.JoinTicket;
import io.tanio.game.ticket.TicketCodec;
import io.tanio.lobby.game.application.GameNode;
import io.tanio.lobby.game.application.NodeApi;
import io.tanio.lobby.game.application.NodeStatus;
import io.tanio.lobby.guild.application.GuildMatches;
import io.tanio.lobby.guild.application.GuildWarNotReady;
import io.tanio.lobby.guild.application.GuildWarSettings;
import io.tanio.lobby.play.application.PartyNotReady;
import io.tanio.lobby.play.application.PlayService;
import io.tanio.test.Answer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Guild War in the lobby (guild-battles.md §3–§7, D165, D175): a guild match is stored after the checks, gets a new closed room with
 * both lineups and a ticket for each starter, and its result rates, scores and pays both guilds once; a starter gets back into its
 * room; the timeout, an admin, a refused room; challenges; the daily limits; the boards. The squads come in LobbySocketTest.
 */
class GuildWarTest extends ApiTest {

    private static final AtomicInteger NEXT_TAG = new AtomicInteger(700);
    private static final String LONG_AGO = "2026-01-01 00:00:00";
    private final TicketCodec codec = new TicketCodec(TICKET_SECRET);

    @Autowired
    PlayService play;
    @Autowired
    GuildMatches matches;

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

    /** Guild War is on; only node 2 plays it. */
    @BeforeEach
    void guildWarOn() throws Exception {
        setting("mode.GUILD_WAR.enabled", 1);
        setting("guild.treasury-daily-cap", 1000);
        nodes.node(2).playable.add("GUILD_WAR");
        poll();
    }

    @AfterEach
    void normalLimits() throws Exception {
        setting("mode.GUILD_WAR.enabled", 0);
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
        assertThat(lineup.getSides()).extracting(NodeApi.Side::getTeam, NodeApi.Side::getGuildId, NodeApi.Side::getAccountIds)
                .containsExactly(tuple(1, blue.guildId, blue.members), tuple(2, red.guildId, red.members));
        for (Long starter : starters(blue, red)) {
            JoinTicket ticket = codec.read(room.getAnswers().get(starter).getTicket(), clock.instant());
            assertThat(ticket.getRoomId()).isEqualTo(room.getRoomId()).isNotEqualTo("2-7");
            assertThat(ticket.getMode().name()).isEqualTo("GUILD_WAR");
            assertThat(ticket.getGuildId()).isEqualTo(blue.members.contains(starter) ? blue.guildId : red.guildId);
        }
        long id = room.getGuildMatchId();
        assertThat(status(id)).as("its room is marked before the tickets").isEqualTo("RESERVED");
        JsonNode details = get(ADMIN, "/admin/lobby/guild-matches/{id}", id).getBody();
        assertThat(details.get("kind").asText()).isEqualTo("RANKED");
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
        assertThatThrownBy(() -> play.playGuildMatch(starters(blue, red), versions, new Store(blue, red, null)))
                .as("the version of most starters counts").isInstanceOf(PartyNotReady.class)
                .extracting(e -> ((PartyNotReady) e).getAccountIds()).isEqualTo(Arrays.asList(old));

        nodes.node(2).refusals.add("NODE_FULL");
        Store store = new Store(blue, red, null);
        assertThatThrownBy(() -> play.playGuildMatch(starters(blue, red), versions(starters(blue, red)), store))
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
            public NodeApi.Lineup store() {
                NodeApi.Lineup lineup = super.store();
                db.update("UPDATE guild_match SET status = 'VOID', end_reason = 'ADMIN' WHERE id = ?", stored); // an admin, meanwhile
                return lineup;
            }
        };
        assertThatThrownBy(() -> play.playGuildMatch(starters(blue, red), versions(starters(blue, red)), store))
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
        assertThatThrownBy(() -> play.playGuildMatch(starters(blue, red), versions(starters(blue, red)), store))
                .hasMessageContaining("No game-server");
        assertThat(challengeStatus(challengeId)).isEqualTo("ACCEPTED");
        matches.notStarted(store.stored, true);
        assertThat(challengeStatus(challengeId)).as("no room: it may be accepted again").isEqualTo("OPEN");
        assertThatThrownBy(() -> start(red, blue, challengeId)).as("the wrong way round").hasMessageContaining("challenge");

        PlayService.GuildRoom room = start(blue, red, challengeId);
        assertThat(nodes.node(2).lineups.get(1).isFriendly()).isTrue();
        assertThat(challengeStatus(challengeId)).isEqualTo("ACCEPTED");
        assertThatThrownBy(() -> matches.create(Arrays.asList(blue.side(), red.side()), challengeId)).hasMessageContaining("challenge");
        assertDone(events(result(UUID.randomUUID(), room.getGuildMatchId(), 2, "GOAL", part(red.members.get(0), 2, 8, 300),
                part(blue.members.get(0), 1, 1, 300))));
        assertThat(status(room.getGuildMatchId())).isEqualTo("FINISHED");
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
        matches.endLate();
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

    // ---------------------------------------------------------------- helpers

    /** A ranked war that ends by GOAL, every starter played and Blue's leader killed 7. @return "rated paid" */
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
        return play.playGuildMatch(starters, versions(starters), new Store(blue, red, challengeId));
    }

    /** As SquadService stores the guild match and marks its room; {@code stored} is its id. */
    private class Store implements PlayService.GuildMatchStore {
        final Team blue;
        final Team red;
        final Long challengeId;
        long stored;

        Store(Team blue, Team red, Long challengeId) {
            this.blue = blue;
            this.red = red;
            this.challengeId = challengeId;
        }

        @Override
        public NodeApi.Lineup store() {
            GuildMatches.Created created = matches.create(Arrays.asList(blue.side(), red.side()), challengeId);
            stored = created.getGuildMatchId();
            List<NodeApi.Side> sides = new ArrayList<>();
            for (int i = 0; i < created.getSides().size(); i++) {
                GuildMatches.Side side = created.getSides().get(i);
                sides.add(new NodeApi.Side(i + 1, side.getGuildId(), side.getAccountIds()));
            }
            return new NodeApi.Lineup(created.getGuildMatchId(), created.isFriendly(), sides);
        }

        @Override
        public boolean opened(long guildMatchId, GameNode node, String roomId) {
            return matches.reserved(guildMatchId, node.getId(), roomId);
        }
    }

    private static List<Long> starters(Team blue, Team red) {
        List<Long> all = new ArrayList<>(blue.members);
        all.addAll(red.members);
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

    private long weekPoints(Team team) {
        return db.queryForList("SELECT points FROM guild_points WHERE guild_id = ? AND period_key LIKE '____-W__'", Long.class,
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

    /** MatchRecorded of ranking for a guild match, ended now. */
    private String result(UUID matchId, long guildMatchId, int winner, String reason, String... participants) {
        String now = clock.instant().toString();
        return "{'eventId': '" + matchId + "', 'type': 'MatchRecorded', 'aggregateId': 1, 'occurredAt': '" + now + "', 'payload':"
                + " {'matchId': '" + matchId + "', 'mode': 'GUILD_WAR', 'endedAt': '" + now + "', 'endReason': '" + reason
                + "', 'winner': " + winner + ", 'participants': [" + String.join(",", participants) + "], 'guildMatchId': "
                + guildMatchId + "}}";
    }
}
