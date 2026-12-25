package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.error.ApiException;
import io.tanio.game.data.Mode;
import io.tanio.game.data.RuleSet;
import io.tanio.game.ticket.JoinTicket;
import io.tanio.game.ticket.TicketCodec;
import io.tanio.lobby.game.application.GameNode;
import io.tanio.lobby.game.application.InGameDirectory;
import io.tanio.lobby.game.application.NodeApi;
import io.tanio.lobby.game.application.RoomReserve;
import io.tanio.lobby.guild.application.GuildMatches;
import io.tanio.lobby.guild.application.GuildWarNotReady;
import io.tanio.lobby.live.application.SquadBook;
import io.tanio.lobby.live.application.SquadService;
import io.tanio.lobby.live.application.SquadsInTests;
import io.tanio.lobby.live.application.TournamentGames;
import io.tanio.lobby.play.application.PlayService;
import io.tanio.test.Answer;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

/**
 * Tournaments from the bracket to the end (guild-battles.md §5.3, D186, step 5f part 2): the slots that are due and their squads, the
 * games stored only while their slot is due, their results (a win, a draw for the better seed), the final's best of 3, the readiness
 * when nobody starts, byes after a slot without a winner, the admin's decide and replay (also of a final between its games), a start
 * without a room or lost in a restart, the cancel of open games, and the end with its places, prizes, boxes and news post. A game
 * starts here as {@link SquadService} starts it (the squads of this test have no sockets). Every test ends its tournament.
 */
class TournamentPlayTest extends TournamentTestBase {

    private final TicketCodec codec = new TicketCodec(TICKET_SECRET);

    @Autowired
    PlayService play;
    @Autowired
    GuildMatches matches;
    @Autowired
    TournamentGames games;
    @Autowired
    SquadService squads;
    @Autowired
    SquadBook book;
    @Autowired
    RoomReserve reserve;

    /** Guild War is on; only node 2 plays it. */
    @BeforeEach
    void guildWarOn() throws Exception {
        setting("mode.GUILD_WAR.enabled", 1);
        nodes.node(2).playable.add("GUILD_WAR");
        poll();
    }

    @AfterEach
    void guildWarOff() throws Exception {
        setting("mode.GUILD_WAR.enabled", 0);
    }

    @Test
    void aTournamentOfFourPlaysItsBracketToItsFinalOfThreeAndPaysItsPlaces() throws Exception {
        List<Team> t = teams(4);
        Instant starts = startsIn();
        long id = seated(t, starts, "{'places': [1000, 600, 300], 'box': {'blue': 20}}");
        assertThat(slots(get(ADMIN, "/admin/lobby/contests/{id}/bracket", id).getBody())).as("seeds 1 v 4 and 2 v 3").containsExactly(
                "1.0 " + t.get(0).guildId + " v " + t.get(3).guildId + " WAITING " + starts,
                "1.1 " + t.get(1).guildId + " v " + t.get(2).guildId + " WAITING " + starts,
                "2.0 null v null WAITING " + starts.plus(Duration.ofMinutes(20)));
        assertThat(squads.tournamentsWithSquads()).doesNotContain(id);

        at(starts.minus(Duration.ofMinutes(3)));
        assertThat(engine.run()).contains("bracket changes 2");
        assertThat(slot(id, 1, 0)).isEqualTo("DUE - 0-0");
        List<SquadService.SquadInfo> open = squadsOf(id);
        assertThat(open).extracting(s -> s.getGuildId() + " " + s.getTournament().getRound() + "." + s.getTournament().getSlot() + "."
                + s.getTournament().getGameNo() + " " + s.getOpener() + " " + s.getSize() + " " + s.getState()).containsExactlyInAnyOrder(
                        t.get(0).guildId + " 1.0.1 0 5 FORMING", t.get(3).guildId + " 1.0.1 0 5 FORMING",
                        t.get(1).guildId + " 1.1.1 0 5 FORMING", t.get(2).guildId + " 1.1.1 0 5 FORMING");
        assertThat(open.get(0).getTournament().getDueAt()).isEqualTo(starts);
        assertThat(engine.run()).as("again: nothing new").doesNotContain("bracket");

        PlayService.GuildRoom first = start(id, 1, 0, 1, t.get(0), t.get(3));
        assertThat(slot(id, 1, 0)).isEqualTo("PLAYING - 0-0");
        NodeApi.Lineup lineup = nodes.node(2).lineups.get(nodes.node(2).lineups.size() - 1);
        assertThat(lineup.getGuildMatchId()).isEqualTo(first.getGuildMatchId());
        assertThat(lineup.isFriendly()).isFalse();
        assertThat(lineup.getRuleSet()).isEqualTo(RuleSet.KILLS);
        assertThat(lineup.getSides().get(0).getGuildId()).as("side A is Blue").isEqualTo(t.get(0).guildId);
        JoinTicket ticket = codec.read(first.getAnswers().get(t.get(3).members.get(2)).getTicket(), clock.instant());
        assertThat(ticket.getBonusPct().toArray()[0]).as("EQUAL stats, the tournament's default").isEqualTo(0.0);
        assertThat(db.queryForObject("SELECT CONCAT_WS(' ', kind, contest_id, bracket_round, bracket_slot, game_no, attempt, rated, paid,"
                + " stat_policy) FROM guild_match WHERE id = ?", String.class, first.getGuildMatchId()))
                .isEqualTo("CONTEST " + id + " 1 0 1 1 0 0 EQUAL");
        assertThat(games.store(new TournamentGames.Key(id, 1, 0, 1), sides(t.get(0), t.get(3)))).as("it plays already").isNull();

        assertDone(events(result(first.getGuildMatchId(), 2, "GOAL", t.get(0), t.get(3))));
        awaitSlot(id, 1, 0, "DECIDED " + t.get(3).guildId + " 0-1"); // the 4th seed won
        assertThat(tournamentOf(t.get(0))).as("out: free again").isNull();
        assertThat(tournamentOf(t.get(3))).isEqualTo(id);
        assertThat(weekPoints(t.get(3))).as("30 for a win").isEqualTo(30);
        assertThat(weekPoints(t.get(0))).isZero();
        assertThat(squadsOf(id)).as("the decided slot's squads closed").extracting(SquadService.SquadInfo::getGuildId)
                .containsExactlyInAnyOrder(t.get(1).guildId, t.get(2).guildId);

        PlayService.GuildRoom second = start(id, 1, 1, 1, t.get(1), t.get(2));
        assertDone(events(result(second.getGuildMatchId(), 0, "TIME", t.get(1), t.get(2))));
        awaitSlot(id, 1, 1, "DECIDED " + t.get(1).guildId + " 1-0"); // a draw: the better seed wins the game
        assertThat(slots(get(ADMIN, "/admin/lobby/contests/{id}/bracket", id).getBody()).get(2)).as("due at the round's time")
                .isEqualTo("2.0 " + t.get(3).guildId + " v " + t.get(1).guildId + " WAITING " + starts.plus(Duration.ofMinutes(20)));
        assertThat(squadsOf(id)).isEmpty();

        Instant finalAt = starts.plus(Duration.ofMinutes(20));
        String[] before = {"0-0", "1-0", "1-1"};
        String[] after = {"WAITING - 1-0", "WAITING - 1-1", "DECIDED " + t.get(1).guildId + " 1-2"};
        for (int game = 1; game <= 3; game++) {
            Instant due = finalAt.plus(Duration.ofMinutes(20L * (game - 1)));
            at(due.minus(Duration.ofMinutes(3)));
            engine.run();
            assertThat(slot(id, 2, 0)).as("game " + game + " is due at its time").isEqualTo("DUE - " + before[game - 1]);
            assertThat(squadsOf(id)).extracting(s -> s.getTournament().getGameNo()).containsOnly(game);
            PlayService.GuildRoom room = start(id, 2, 0, game, t.get(3), t.get(1));
            assertDone(events(result(room.getGuildMatchId(), game == 1 ? 1 : 2, "GOAL", t.get(3), t.get(1))));
            awaitSlot(id, 2, 0, after[game - 1]);
        }
        awaitStatus(id, "CLOSING");
        assertThat(places(id)).containsExactly(t.get(1).guildId + " 1", t.get(3).guildId + " 2", t.get(0).guildId + " 3",
                t.get(2).guildId + " 3");
        assertThat(prizes(id)).as("both semi-final losers get the 3rd place's prize").containsExactly(t.get(1).guildId + " 1 1000",
                t.get(3).guildId + " 2 600", t.get(0).guildId + " 3 300", t.get(2).guildId + " 3 300");
        for (Team team : t) {
            assertThat(tournamentOf(team)).isNull();
        }
        assertThat(weekPoints(t.get(1))).as("two final games").isEqualTo(60);

        assertThat(engine.run()).contains("paid 4", "finished 1");
        assertThat(status(id)).isEqualTo("FINISHED");
        assertThat(count("outbox WHERE type = 'ContestRewardIssued' AND JSON_EXTRACT(payload, '$.contestId') = ?", id))
                .as("a box for each of the 20 players who played a game to its end").isEqualTo(20);
        assertThat(news("contest-" + id + "-end").get(1)).isEqualTo("1st " + shown(t.get(1)) + " · 2nd " + shown(t.get(3)) + " · 3rd "
                + shown(t.get(0)) + " · 3rd " + shown(t.get(2)) + ". The prizes are in the guild treasuries.");
        Answer standings = get(ADMIN, "/admin/lobby/contests/{id}/standings", id);
        assertThat(standings.getBody().findValues("place").stream().map(JsonNode::asInt)).containsExactly(1, 2, 3, 3);
        Answer seen = get(t.get(2).members.get(1), "/social/contests/{id}", id);
        assertThat(seen.at("bracket").findValues("status").stream().map(JsonNode::asText)).containsOnly("DECIDED");
        assertThat(seen.at("standings")).as("the players see the places").hasSize(4);
        assertThat(seen.at("myGuild.place").asInt()).isEqualTo(3);
        assertThat(seen.at("myGuild.treasuryBlue").asLong()).isEqualTo(300);
    }

    @Test
    void theReadinessDecidesWithoutAStartAndAnAdminDecidesOrReplaysASlot() throws Exception {
        List<Team> t = teams(5);
        Instant starts = startsIn();
        long id = seated(t, starts, null);
        assertThat(slots(get(ADMIN, "/admin/lobby/contests/{id}/bracket", id).getBody())).as("a bracket of 8: the top 3 seeds have byes")
                .containsExactly("1.0 " + t.get(0).guildId + " v null DECIDED " + starts,
                        "1.1 " + t.get(3).guildId + " v " + t.get(4).guildId + " WAITING " + starts,
                        "1.2 " + t.get(1).guildId + " v null DECIDED " + starts,
                        "1.3 " + t.get(2).guildId + " v null DECIDED " + starts,
                        "2.0 " + t.get(0).guildId + " v null WAITING " + starts.plus(Duration.ofMinutes(20)),
                        "2.1 " + t.get(1).guildId + " v " + t.get(2).guildId + " WAITING " + starts.plus(Duration.ofMinutes(20)),
                        "3.0 null v null WAITING " + starts.plus(Duration.ofMinutes(40)));
        at(starts.minus(Duration.ofMinutes(3)));
        engine.run();
        assertThat(slot(id, 1, 1)).isEqualTo("DUE - 0-0");

        assertThat(post(ADMIN, "/admin/lobby/contests/{id}/bracket/2/0/decide", "{'winnerGuildId': " + t.get(0).guildId
                + ", 'reason': 'a test'}", id).errorCode()).as("its other guild comes from slot 1.1").isEqualTo("CONTEST_SLOT_WAITING");
        String decide = "/admin/lobby/contests/{id}/bracket/2/1/decide";
        assertThat(post(ADMIN, decide, "{'winnerGuildId': " + t.get(0).guildId + ", 'reason': 'a test'}", id).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(post(ADMIN, "/admin/lobby/contests/{id}/bracket/4/0/decide", "{'winnerGuildId': 1, 'reason': 'a test'}", id)
                .errorCode()).isEqualTo("CONTEST_SLOT_NOT_FOUND");
        Answer decided = post(ADMIN, decide, "{'winnerGuildId': " + t.get(2).guildId + ", 'reason': 'a test'}", id);
        assertThat(decided.getStatus()).as(decided.getBody().toString()).isEqualTo(200);
        assertThat(slots(decided.getBody()).get(5)).startsWith("2.1 " + t.get(1).guildId + " v " + t.get(2).guildId + " DECIDED");
        assertThat(slot(id, 2, 1)).isEqualTo("DECIDED " + t.get(2).guildId + " 0-0");
        assertThat(tournamentOf(t.get(1))).isNull();
        assertThat(audit("CONTEST_SLOT_DECIDE", id)).startsWith("a test").contains("\"winnerGuildId\": " + t.get(2).guildId);
        assertThat(post(ADMIN, decide, "{'winnerGuildId': " + t.get(2).guildId + ", 'reason': 'a test'}", id).errorCode())
                .isEqualTo("CONTEST_SLOT_DECIDED");
        assertThat(replay(id, 1, 0).errorCode()).isEqualTo("CONTEST_SLOT_BYE");

        at(starts.plus(Duration.ofMinutes(3)));
        engine.run();
        assertThat(slot(id, 1, 1)).as("neither came: both are out").isEqualTo("DECIDED - 0-0");
        assertThat(slot(id, 2, 0)).as("a bye: its other side stays empty").isEqualTo("DECIDED " + t.get(0).guildId + " 0-0");
        assertThat(slots(get(ADMIN, "/admin/lobby/contests/{id}/bracket", id).getBody()).get(6)).isEqualTo("3.0 " + t.get(0).guildId
                + " v " + t.get(2).guildId + " WAITING " + starts.plus(Duration.ofMinutes(40)));
        assertThat(tournamentOf(t.get(3))).isNull();
        assertThat(tournamentOf(t.get(4))).isNull();
        assertThat(replay(id, 1, 1).errorCode()).isEqualTo("CONTEST_SLOT_NEXT_BEGUN");

        Answer replayed = replay(id, 2, 1);
        assertThat(replayed.getStatus()).as(replayed.getBody().toString()).isEqualTo(200);
        assertThat(slot(id, 2, 1)).as("its squads open at once").isEqualTo("DUE - 0-0");
        assertThat(slots(replayed.getBody()).get(6)).startsWith("3.0 " + t.get(0).guildId + " v null WAITING");
        assertThat(tournamentOf(t.get(1))).as("in it again").isEqualTo(id);
        assertThat(squadsOf(id)).extracting(SquadService.SquadInfo::getGuildId).containsExactlyInAnyOrder(t.get(1).guildId,
                t.get(2).guildId);
        assertThat(audit("CONTEST_SLOT_REPLAY", id)).startsWith("a test");

        PlayService.GuildRoom room = start(id, 2, 1, 1, t.get(1), t.get(2));
        Answer voided = post(ADMIN, decide, "{'winnerGuildId': " + t.get(1).guildId + ", 'reason': 'a test'}", id);
        assertThat(voided.getStatus()).as(voided.getBody().toString()).isEqualTo(200);
        assertThat(matchState(room.getGuildMatchId())).isEqualTo("VOID ADMIN");
        assertThat(audit("CONTEST_SLOT_DECIDE", id)).contains("\"voidedGuildMatchId\": " + room.getGuildMatchId());
        assertThat(slot(id, 2, 1)).isEqualTo("DECIDED " + t.get(1).guildId + " 0-0");

        Instant finalAt = starts.plus(Duration.ofMinutes(40));
        at(finalAt.minus(Duration.ofMinutes(3)));
        engine.run();
        assertThat(slot(id, 3, 0)).isEqualTo("DUE - 0-0");
        SquadsInTests.joinReady(book, t.get(0).guildId, t.get(0).members.subList(0, 3).stream().mapToLong(Long::longValue).toArray());
        SquadsInTests.joinReady(book, t.get(1).guildId, t.get(1).members.subList(1, 4).stream().mapToLong(Long::longValue).toArray());
        at(finalAt.plus(Duration.ofMinutes(3)));
        engine.run();
        assertThat(slot(id, 3, 0)).as("both ready: they wait for a start").isEqualTo("DUE - 0-0");
        at(finalAt.plus(Duration.ofMinutes(10)));
        engine.run();
        assertThat(slot(id, 3, 0)).as("no start for 10 min: the better seed").isEqualTo("WAITING - 1-0");

        at(finalAt.plus(Duration.ofMinutes(17)));
        engine.run();
        assertThat(slot(id, 3, 0)).isEqualTo("DUE - 1-0");
        assertThat(squadsOf(id)).as("the squads of game 2, nobody in them").extracting(s -> s.getTournament().getGameNo() + " "
                + s.getMembers().size()).containsOnly("2 0");
        SquadsInTests.joinReady(book, t.get(1).guildId, t.get(1).members.subList(0, 3).stream().mapToLong(Long::longValue).toArray());
        assertThat(squads.readyFor(t.get(1).guildId, new TournamentGames.Key(id, 3, 0, 2))).isEqualTo(3);
        at(finalAt.plus(Duration.ofMinutes(23)));
        engine.run();
        assertThat(slot(id, 3, 0)).as("only one came").isEqualTo("WAITING - 1-1");

        db.update("UPDATE guild SET status = 'DISBANDED' WHERE id = ?", t.get(4).guildId); // gone: no place, no prize
        at(finalAt.plus(Duration.ofMinutes(37)));
        engine.run();
        at(finalAt.plus(Duration.ofMinutes(43)));
        assertThat(engine.run()).as("the end, then its prizes in the same run").contains("paid 4", "finished 1");
        assertThat(slot(id, 3, 0)).as("neither came at 1-1: nobody wins").isEqualTo("DECIDED - 1-1");
        assertThat(places(id)).containsExactly(t.get(0).guildId + " 2", t.get(1).guildId + " 2", t.get(2).guildId + " 3",
                t.get(3).guildId + " 5", t.get(4).guildId + " -");
        assertThat(prizes(id)).as("the default prizes by place").containsExactly(t.get(0).guildId + " 2 6000",
                t.get(1).guildId + " 2 6000", t.get(2).guildId + " 3 3000", t.get(3).guildId + " 5 1500");
        assertThat(status(id)).isEqualTo("FINISHED");
        assertThat(news("contest-" + id + "-end").get(1)).as("no 1st place").startsWith("2nd " + shown(t.get(0)) + " · 2nd ");
        assertThat(squads.tournamentsWithSquads()).doesNotContain(id);
    }

    @Test
    void aSlotThatOpensLateGetsItsFullTimeAndTheGuildsOfALateTournamentStayBusy() throws Exception {
        List<Team> t = teams(4);
        Instant starts = startsIn();
        long id = seated(t, starts, null);
        at(starts.plus(Duration.ofMinutes(5))); // the engine was away since the seating
        Instant before = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        engine.run();
        assertThat(slot(id, 1, 0)).isEqualTo("DUE - 0-0");
        assertThat(db.queryForObject("SELECT starts_at FROM contest_bracket WHERE contest_id = ? AND round = 1 AND slot = 0",
                Timestamp.class, id).toInstant()).as("3 min from the run").isBetween(before.plus(Duration.ofMinutes(3)),
                clock.instant().plus(Duration.ofMinutes(3)));
        at(clock.instant().plus(Duration.ofMinutes(5)));
        engine.run();
        assertThat(slot(id, 1, 0)).as("before, the readiness decided at once: neither came").isEqualTo("DUE - 0-0");

        db.update("UPDATE guild SET tournament_until = ? WHERE tournament_id = ?", Timestamp.from(clock.instant().plusSeconds(600)), id);
        engine.run();
        assertThat(db.queryForObject("SELECT MIN(tournament_until) FROM guild WHERE tournament_id = ?", Timestamp.class, id).toInstant())
                .as("busy an hour ahead and more").isAfter(clock.instant().plus(Duration.ofMinutes(60)));
        assertThat(tournamentOf(t.get(0))).isEqualTo(id);
    }

    @Test
    void aGameIsStoredOnlyWhileItsSlotIsDueAndAStartWithoutARoomTriesAgain() throws Exception {
        List<Team> t = teams(4);
        Instant starts = startsIn();
        long id = seated(t, starts, null);
        assertThat(games.store(new TournamentGames.Key(id, 1, 0, 1), sides(t.get(0), t.get(3)))).as("not due yet").isNull();
        at(starts.minus(Duration.ofMinutes(3)));
        engine.run();
        assertThat(games.store(new TournamentGames.Key(id, 1, 0, 2), sides(t.get(0), t.get(3)))).as("another game").isNull();
        assertThat(games.store(new TournamentGames.Key(id, 1, 0, 1), sides(t.get(3), t.get(0)))).as("the sides turned").isNull();
        List<Long> stranger = new ArrayList<>(t.get(3).members.subList(0, 4));
        stranger.add(t.get(2).members.get(4));
        assertThatThrownBy(() -> games.store(new TournamentGames.Key(id, 1, 0, 1), Arrays.asList(new GuildMatches.Side(t.get(0).guildId,
                t.get(0).members), new GuildMatches.Side(t.get(3).guildId, stranger)))).isInstanceOf(GuildWarNotReady.class);
        db.update("INSERT INTO guild_match (kind, players_per_side, rule_set, rated, paid, status, created_at)"
                + " VALUES ('RANKED', 5, 'KILLS', TRUE, TRUE, 'RESERVED', NOW(3))");
        long war = db.queryForObject("SELECT MAX(id) FROM guild_match", Long.class);
        db.update("INSERT INTO guild_match_side (guild_match_id, team, guild_id) VALUES (?, 1, ?)", war, t.get(3).guildId);
        assertThatThrownBy(() -> games.store(new TournamentGames.Key(id, 1, 0, 1), sides(t.get(0), t.get(3))))
                .as("a war started before the check-in still plays").isInstanceOf(GuildWarNotReady.class)
                .hasMessageContaining("plays a guild match already");
        db.update("UPDATE guild_match SET status = 'FINISHED' WHERE id = ?", war);
        assertThat(slot(id, 1, 0)).isEqualTo("DUE - 0-0");
        assertThat(count("guild_match WHERE contest_id = ?", id)).isZero();

        nodes.node(2).refusals.add("ROOM_FULL");
        assertThatThrownBy(() -> start(id, 1, 0, 1, t.get(0), t.get(3))).isInstanceOf(ApiException.class).hasMessageContaining("room");
        assertThat(slot(id, 1, 0)).as("it may start again").isEqualTo("DUE - 0-0");
        assertThat(db.queryForObject("SELECT CONCAT(status, ' ', end_reason, ' ', attempt) FROM guild_match WHERE contest_id = ?",
                String.class, id)).isEqualTo("VOID NO_ROOM 1");
        PlayService.GuildRoom room = start(id, 1, 0, 1, t.get(0), t.get(3));
        assertThat(db.queryForObject("SELECT attempt FROM guild_match WHERE id = ?", Integer.class, room.getGuildMatchId())).isEqualTo(2);
        matches.notStarted(room.getGuildMatchId(), true); // as if the lobby stopped before the slot heard of it
        engine.run();
        assertThat(slot(id, 1, 0)).as("its game never started: due again").isEqualTo("DUE - 0-0");

        assertThat(cancel(id).getStatus()).isEqualTo(200);
        assertThat(squads.tournamentsWithSquads()).as("the cancel closes its squads").doesNotContain(id);
        assertThat(tournamentOf(t.get(0))).isNull();
        assertThat(engine.run()).doesNotContain("bracket");
    }

    @Test
    void aReplayedFinalPlaysFromGameOneALostStartIsDueAgainAndACancelVoidsTheOpenGame() throws Exception {
        List<Team> t = teams(4);
        Instant starts = startsIn();
        long id = seated(t, starts, null);
        at(starts.minus(Duration.ofMinutes(3)));
        engine.run();
        for (int slot = 0; slot <= 1; slot++) {
            assertThat(post(ADMIN, "/admin/lobby/contests/{id}/bracket/1/" + slot + "/decide", "{'winnerGuildId': " + t.get(slot).guildId
                    + ", 'reason': 'a test'}", id).getStatus()).isEqualTo(200);
        }
        Instant finalAt = starts.plus(Duration.ofMinutes(20));
        assertThat(slot(id, 2, 0)).isEqualTo("WAITING - 0-0");
        assertThat(replay(id, 2, 0).errorCode()).as("its first game is ahead: its time stays").isEqualTo("CONTEST_SLOT_NOT_BEGUN");

        at(finalAt.minus(Duration.ofMinutes(3)));
        engine.run();
        PlayService.GuildRoom first = start(id, 2, 0, 1, t.get(0), t.get(1));
        assertDone(events(result(first.getGuildMatchId(), 1, "GOAL", t.get(0), t.get(1))));
        awaitSlot(id, 2, 0, "WAITING - 1-0");
        assertThat(replay(id, 1, 1).errorCode()).as("the final is between its games").isEqualTo("CONTEST_SLOT_NEXT_BEGUN");

        at(finalAt.plus(Duration.ofMinutes(17)));
        engine.run();
        PlayService.GuildRoom second = start(id, 2, 0, 2, t.get(0), t.get(1));
        Answer replayed = replay(id, 2, 0);
        assertThat(replayed.getStatus()).as(replayed.getBody().toString()).isEqualTo(200);
        assertThat(matchState(second.getGuildMatchId())).isEqualTo("VOID ADMIN");
        assertDone(events(result(second.getGuildMatchId(), 1, "GOAL", t.get(0), t.get(1)))); // its room ends: it counts nothing
        assertThat(weekPoints(t.get(0))).isEqualTo(30);
        assertThat(slot(id, 2, 0)).as("from game 1 again").isEqualTo("DUE - 0-0");
        clock.goForward(InGameDirectory.TICKET_KEEP); // the tickets of the last start end
        PlayService.GuildRoom again = start(id, 2, 0, 1, t.get(0), t.get(1));
        assertThat(db.queryForObject("SELECT attempt FROM guild_match WHERE id = ?", Integer.class, again.getGuildMatchId())).isEqualTo(2);
        engine.run();
        assertThat(slot(id, 2, 0)).as("its newest game plays, not the old game 2").isEqualTo("PLAYING - 0-0");

        db.update("UPDATE guild_match SET status = 'CREATED', room_id = NULL, created_at = '2020-01-01 00:00:00' WHERE id = ?",
                again.getGuildMatchId()); // stored by the lobby before its restart, without a room yet
        engine.run();
        assertThat(matchState(again.getGuildMatchId())).isEqualTo("VOID START_FAILED");
        assertThat(slot(id, 2, 0)).isEqualTo("DUE - 0-0");
        assertThat(db.queryForObject("SELECT starts_at FROM contest_bracket WHERE contest_id = ? AND round = 2", Timestamp.class, id)
                .toInstant()).as("its full time from now").isAfter(clock.instant().plus(Duration.ofSeconds(170)));

        clock.goForward(InGameDirectory.TICKET_KEEP);
        PlayService.GuildRoom open = start(id, 2, 0, 1, t.get(0), t.get(1));
        assertThat(weekPoints(t.get(0))).isEqualTo(30);
        assertThat(cancel(id).getStatus()).isEqualTo(200);
        assertThat(matchState(open.getGuildMatchId())).as("the cancel ends its open game").isEqualTo("VOID ADMIN");
        assertDone(events(result(open.getGuildMatchId(), 1, "GOAL", t.get(0), t.get(1))));
        assertThat(weekPoints(t.get(0))).as("a cancelled tournament's game pays nothing").isEqualTo(30);
        assertThat(squads.tournamentsWithSquads()).doesNotContain(id);
    }

    /** A game started as {@link SquadService} starts it: stored by the tournament, VOID and due again if it gets no room. */
    private PlayService.GuildRoom start(long contestId, int round, int slot, int gameNo, Team a, Team b) {
        TournamentGames.Key key = new TournamentGames.Key(contestId, round, slot, gameNo);
        List<GuildMatches.Side> sides = sides(a, b);
        List<Long> starters = new ArrayList<>(a.members);
        starters.addAll(b.members);
        Map<Long, Integer> versions = new HashMap<>();
        starters.forEach(s -> versions.put(s, 1));
        long[] stored = {0};
        try {
            return play.playGuildMatch(Mode.GUILD_WAR, starters, versions, new PlayService.GuildMatchStore() {
                @Override
                public GuildMatches.Created store() {
                    GuildMatches.Created created = games.store(key, sides);
                    if (created == null) {
                        throw new ApiException(HttpStatus.CONFLICT, "CONTEST_GAME_DECIDED", "This tournament game is decided");
                    }
                    stored[0] = created.getGuildMatchId();
                    return created;
                }

                @Override
                public boolean opened(long guildMatchId, GameNode node, String roomId) {
                    return matches.reserved(guildMatchId, node.getId(), roomId);
                }

                @Override
                public boolean tournamentGame() {
                    return true;
                }
            });
        } catch (ApiException e) {
            if (stored[0] != 0) {
                games.notStarted(key, stored[0], "PLAY_NO_ROOM".equals(e.getCode()));
            }
            throw e;
        }
    }

    /**
     * The room reserve (D188, step 6a): 10 min before the start the checked-in guilds count, then the slots due without a room; FFA
     * opens no new room on the Guild War node while its free rooms are no more than the reserve, the tournament games take them, and
     * the reserve ends with the games that got their rooms, with the setting at 0, and 2 min after the engine's last count.
     */
    @Test
    void theRoomReserveKeepsRoomsFreeForTheGamesOfARoundAndEndsWithThem() throws Exception {
        List<Team> t = teams(4);
        Instant starts = startsIn();
        setting("contest.enabled", 1);
        long id = tournament(clock.instant(), starts);
        for (int i = 0; i < t.size(); i++) {
            assertThat(register(t.get(i), id, t.get(i).members).getStatus()).isEqualTo(200);
            ratings(t.get(i), 1600 - 100 * i);
        }
        at(starts.minus(Duration.ofMinutes(15)));
        engine.run();
        assertThat(reserve.rooms(clock.instant())).as("the start is 15 min away").isZero();
        for (Team team : t) {
            assertThat(checkIn(team, id).getStatus()).isEqualTo(200);
        }
        nodes.node(1).maxRooms = 1;
        nodes.node(1).room("1-1", 18, 0, 10);
        nodes.node(2).maxRooms = 3;
        nodes.node(2).room("2-1", 18, 0, 10);
        nodes.node(2).room("2-2", 18, 0, 10);
        poll();

        at(starts.minus(Duration.ofMinutes(10)));
        engine.run();
        assertThat(reserve.rooms(clock.instant())).as("4 checked in: 2 games").isEqualTo(2);
        Answer online = get(ADMIN, "/admin/lobby/online");
        assertThat(online.at("roomReserve.rooms").asInt()).isEqualTo(2);
        assertThat(online.at("roomReserve.freeRooms").asInt()).as("3 rooms, 2 open").isEqualTo(1);
        assertThat(online.at("roomReserve.holdingBack").asBoolean()).isTrue();
        Answer held = play(player());
        assertThat(held.errorCode()).as(held.getBody().toString()).isEqualTo("PLAY_NO_ROOM");
        assertThat(held.text("error.message")).contains("tournament");

        nodes.node(2).rooms.removeIf(r -> r.getId().equals("2-2")); // an FFA room closed: 2 free for 2 games
        poll();
        at(starts.minus(Duration.ofMinutes(5)));
        assertThat(engine.run()).contains("seated 1");
        at(starts.minus(Duration.ofMinutes(3)));
        engine.run();
        assertThat(reserve.rooms(clock.instant())).as("both slots due").isEqualTo(2);
        assertThat(play.reserveState().isHoldingBack()).isTrue();
        assertThat(start(id, 1, 0, 1, t.get(0), t.get(3)).getNode().getId()).as("a tournament game takes a held room").isEqualTo(2);
        poll();
        engine.run();
        assertThat(reserve.rooms(clock.instant())).as("one game has its room").isEqualTo(1);
        assertThat(start(id, 1, 1, 1, t.get(1), t.get(2)).getNode().getId()).isEqualTo(2);
        poll();
        engine.run();
        assertThat(reserve.rooms(clock.instant())).as("the final is due in 23 min").isZero();
        assertThat(play.reserveState().isHoldingBack()).isFalse();
        at(starts.plus(Duration.ofMinutes(10)));
        engine.run();
        assertThat(reserve.rooms(clock.instant())).as("the final while its guilds play: their rooms close at the end").isEqualTo(1);
        setting("mode.GUILD_WAR.enabled", 0);
        engine.run();
        assertThat(reserve.rooms(clock.instant())).as("Guild War switched off: no game starts").isZero();
        setting("mode.GUILD_WAR.enabled", 1);

        setting("contest.room-reserve-minutes", 0);
        reserve.hold(5, clock.instant());
        engine.run();
        assertThat(reserve.rooms(clock.instant())).as("switched off").isZero();
        setting("contest.room-reserve-minutes", 10);
        reserve.hold(5, clock.instant());
        clock.goForward(RoomReserve.KEEP);
        assertThat(reserve.rooms(clock.instant())).as("no count for 2 min: it ends").isZero();

        assertThat(cancel(id).getStatus()).isEqualTo(200);
        engine.run();
        assertThat(reserve.rooms(clock.instant())).isZero();
    }

    private static List<GuildMatches.Side> sides(Team a, Team b) {
        return Arrays.asList(new GuildMatches.Side(a.guildId, a.members), new GuildMatches.Side(b.guildId, b.members));
    }

    private List<Team> teams(int n) throws Exception {
        List<Team> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            list.add(team());
        }
        return list;
    }

    private Instant startsIn() {
        return clock.instant().plus(Duration.ofHours(1)).truncatedTo(ChronoUnit.MINUTES);
    }

    /** A tournament of these guilds, 5 a side, checked in and seated 5 min before its start; the seeds in the order of the list. */
    private long seated(List<Team> teams, Instant starts, String prizes) throws Exception {
        setting("contest.enabled", 1);
        long id = tournament(clock.instant(), starts);
        if (prizes != null) {
            assertThat(change(id, "{'prizes': " + prizes + "}").getStatus()).isEqualTo(200);
        }
        for (int i = 0; i < teams.size(); i++) {
            assertThat(register(teams.get(i), id, teams.get(i).members).getStatus()).isEqualTo(200);
            ratings(teams.get(i), 1600 - 100 * i);
        }
        at(starts.minus(Duration.ofMinutes(15)));
        for (Team team : teams) {
            assertThat(checkIn(team, id).getStatus()).isEqualTo(200);
        }
        at(starts.minus(Duration.ofMinutes(5)));
        assertThat(engine.run()).contains("seated 1");
        return id;
    }

    private void at(Instant moment) {
        Duration ahead = Duration.between(clock.instant(), moment);
        if (!ahead.isNegative()) {
            clock.goForward(ahead);
        }
    }

    private Answer replay(long contestId, int round, int slot) throws Exception {
        return post(ADMIN, "/admin/lobby/contests/{id}/bracket/" + round + "/" + slot + "/replay", "{'reason': 'a test'}", contestId);
    }

    private List<SquadService.SquadInfo> squadsOf(long contestId) {
        return squads.list().stream().filter(s -> s.getTournament() != null && s.getTournament().getContestId() == contestId)
                .collect(Collectors.toList());
    }

    private String matchState(long guildMatchId) {
        return db.queryForObject("SELECT CONCAT(status, ' ', end_reason) FROM guild_match WHERE id = ?", String.class, guildMatchId);
    }

    /** "status winner winsA-winsB" of a slot; "-" without a winner. */
    private String slot(long contestId, int round, int slot) {
        return db.queryForObject("SELECT CONCAT(status, ' ', IFNULL(winner_guild_id, '-'), ' ', wins_a, '-', wins_b) FROM contest_bracket"
                + " WHERE contest_id = ? AND round = ? AND slot = ?", String.class, contestId, round, slot);
    }

    /** A result runs its tournament on a thread of its own. */
    private void awaitSlot(long contestId, int round, int slot, String expected) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        String now;
        while (!(now = slot(contestId, round, slot)).equals(expected)) {
            assertThat(System.nanoTime()).as("slot " + round + "." + slot + " is " + now + ", not " + expected).isLessThan(end);
            Thread.sleep(20);
        }
    }

    private void awaitStatus(long contestId, String expected) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!status(contestId).equals(expected)) {
            assertThat(System.nanoTime()).as("the contest is " + status(contestId)).isLessThan(end);
            Thread.sleep(20);
        }
    }

    /** "guild place" of the entries, by place ("-": out). */
    private List<String> places(long contestId) {
        return db.queryForList("SELECT CONCAT(guild_id, ' ', IFNULL(final_place, '-')) FROM contest_entry WHERE contest_id = ?"
                + " ORDER BY final_place IS NULL, final_place, guild_id", String.class, contestId);
    }

    private List<String> prizes(long contestId) {
        return db.queryForList("SELECT CONCAT(guild_id, ' ', place, ' ', treasury_blue) FROM contest_prize WHERE contest_id = ?"
                + " ORDER BY place, guild_id", String.class, contestId);
    }

    private long weekPoints(Team team) {
        return db.queryForObject("SELECT IFNULL(SUM(points), 0) FROM guild_points WHERE guild_id = ? AND period_key LIKE '____-W__'",
                Long.class, team.guildId);
    }

    private String shown(Team team) {
        return db.queryForObject("SELECT CONCAT('[', tag, '] ', name) FROM guild WHERE id = ?", String.class, team.guildId);
    }

    /** MatchRecorded of ranking for a game, ended now: every starter played. */
    private String result(long guildMatchId, int winner, String reason, Team blue, Team red) {
        UUID matchId = UUID.randomUUID();
        String now = clock.instant().toString();
        List<String> parts = new ArrayList<>();
        for (int team = 1; team <= 2; team++) {
            for (Long account : (team == 1 ? blue : red).members) {
                parts.add("{'accountId': " + account + ", 'team': " + team + ", 'guildId': null, 'won': null, 'qualified': true,"
                        + " 'kills': " + (team == winner ? 2 : 1) + ", 'seconds': 300}");
            }
        }
        return "{'eventId': '" + matchId + "', 'type': 'MatchRecorded', 'aggregateId': 1, 'occurredAt': '" + now + "', 'payload':"
                + " {'matchId': '" + matchId + "', 'mode': 'GUILD_WAR', 'endedAt': '" + now + "', 'endReason': '" + reason
                + "', 'winner': " + winner + ", 'participants': [" + String.join(",", parts) + "], 'guildMatchId': " + guildMatchId
                + "}}";
    }
}
