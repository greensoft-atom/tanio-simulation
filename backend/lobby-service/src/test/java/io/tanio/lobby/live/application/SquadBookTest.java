package io.tanio.lobby.live.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tanio.common.error.ApiException;
import io.tanio.game.data.Mode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongPredicate;
import java.util.function.LongUnaryOperator;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Guild squads in memory (guild-battles.md §4, D175, D179): forming, the queues and their matchers, a start, its failure, the match
 * end.
 */
class SquadBookTest {

    private static final Instant T0 = Instant.parse("2026-12-23T19:00:00Z");
    private static final Mode WAR = Mode.GUILD_WAR;
    private static final Mode CLASH = Mode.GUILD_CLASH;
    private static final Set<Mode> OPEN = EnumSet.of(WAR, CLASH);
    private static final Set<Mode> CLOSED = EnumSet.noneOf(Mode.class);
    private static final TournamentGames.Key GAME = new TournamentGames.Key(9, 1, 0, 1);

    private final SquadBook book = new SquadBook();
    private final Set<Long> offline = new HashSet<>();
    private final LongPredicate online = account -> !offline.contains(account);
    /** Account → guild: accounts 100–199 are in guild 1, 200–299 in guild 2, and so on. */
    private final Map<Long, Long> moved = new HashMap<>();
    private final LongUnaryOperator guildOf = account -> moved.getOrDefault(account, account / 100);

    @Test
    void aSquadFormsUpToItsSizeAndOnlyItsOpenerKicksQueuesAndCloses() {
        assertThat(squads(book.open(1, 100, 5, T0))).containsExactly("1:FORMING:[100]:[100]");
        assertRefused(() -> book.open(1, 101, 5, T0), "GUILD_SQUAD_EXISTS");
        assertRefused(() -> book.join(2, 200), "GUILD_SQUAD_NONE");
        for (long a = 101; a <= 104; a++) {
            book.join(1, a);
        }
        assertThat(book.join(1, 101).changed).as("again: nothing").isEmpty();
        assertRefused(() -> book.join(1, 105), "GUILD_SQUAD_FULL");
        assertRefused(() -> book.kick(101, 102), "GUILD_SQUAD_NOT_OPENER");
        assertRefused(() -> book.queue(100, WAR, 1000, T0), "GUILD_SQUAD_NOT_READY");

        SquadBook.Outcome kicked = book.kick(100, 104);
        assertThat(gone(kicked)).containsExactly("104:KICKED");
        assertThat(book.of(104)).isNull();
        book.join(1, 105);
        readyAll(100, 101, 102, 103, 105);
        assertThat(squads(book.queue(100, WAR, 1000, T0)))
                .containsExactly("1:QUEUED:[100, 101, 102, 103, 105]:[100, 101, 102, 103, 105]");
        assertRefused(() -> book.join(1, 106), "GUILD_SQUAD_BUSY");

        assertThat(squads(book.ready(102, false))).as("not ready: out of the queue").containsExactly(
                "1:FORMING:[100, 101, 102, 103, 105]:[100, 101, 103, 105]");
        book.ready(102, true);
        book.queue(100, WAR, 1000, T0);
        assertThat(squads(book.leave(103))).as("not full: out of the queue")
                .containsExactly("1:FORMING:[100, 101, 102, 105]:[100, 101, 102, 105]");

        SquadBook.Outcome closed = book.leave(100);
        assertThat(gone(closed)).containsExactly("100:CLOSED", "101:CLOSED", "102:CLOSED", "105:CLOSED");
        assertThat(closed.ended).containsEntry(1L, 1L);
        assertThat(book.sizes()).containsExactly(0, 0, 0, 0);
        assertThat(book.leave(100).gone).as("idempotent").isEmpty();
    }

    @Test
    void theQueuePairsTheLongestWaitingSquadWithAGapThatGrowsWithTheWait() {
        queued(1, 1000, T0);
        queued(2, 1300, T0.plusSeconds(5));
        queued(3, 1130, T0.plusSeconds(10));
        assertThat(groups(T0.plusSeconds(14))).as("gaps 300, 130 and 170: more than 100").isEmpty();
        assertThat(groups(T0.plusSeconds(15))).as("15 s of the longer wait: 150").containsExactly("1-3");
        assertThat(book.of(100).getState()).isEqualTo("STARTING");
        assertThat(groups(T0.plusSeconds(30))).as("one squad left").isEmpty();

        queued(4, 2000, T0.plusSeconds(30));
        assertThat(groups(T0.plusSeconds(124))).as("squad 2 waited 119 s: 450").isEmpty();
        assertThat(groups(T0.plusSeconds(125))).as("any gap after 2 min").containsExactly("2-4");
        assertThat(SquadBook.allowedGap(Duration.ZERO)).isEqualTo(100);
        assertThat(SquadBook.allowedGap(Duration.ofSeconds(44))).isEqualTo(200);
        assertThat(SquadBook.allowedGap(Duration.ofMinutes(2))).isEqualTo(Long.MAX_VALUE);
    }

    /**
     * The room reserve for tournament games (D188): the queues start only as many groups as there are rooms above it; the others wait
     * and keep their time, and a start that the reserve held back goes back to the queue.
     */
    @Test
    void theQueuesStartOnlyAsManyGroupsAsTheRoomReserveLeavesAndKeepTheirWait() {
        queued(1, 1000, T0);
        queued(2, 1400, T0);
        queued(3, 1000, T0);
        queued(4, 1400, T0);
        queued(5, CLASH, 1000, T0);
        queued(6, CLASH, 1000, T0);
        queued(7, CLASH, 1000, T0);
        for (int s = 0; s <= 200; s += 50) {
            assertThat(book.tick(T0.plusSeconds(s), online, guildOf, OPEN, 0).getGroups()).as("no room at %d s", s).isEmpty();
        }
        assertThat(book.of(100).getState()).as("still queued").isEqualTo("QUEUED");
        List<SquadBook.Group> one = book.tick(T0.plusSeconds(201), online, guildOf, OPEN, 1).getGroups();
        assertThat(one).as("one room: the longest wait first, any gap after 2 min").hasSize(1);
        assertThat(squads(book.failed(one.get(0), Collections.<Long>emptySet(), true))).as("held back: back to the queue")
                .containsExactlyInAnyOrder("1:QUEUED:[100, 101, 102, 103, 104]:[100, 101, 102, 103, 104]",
                        "2:QUEUED:[200, 201, 202, 203, 204]:[200, 201, 202, 203, 204]");
        assertThat(groups(T0.plusSeconds(202))).as("the wait counted on; the clash of 3 after 60 s")
                .containsExactlyInAnyOrder("1-2", "3-4", "5-6-7");
    }

    @Test
    void aFailedStartSendsBackAQueuedSquadUnlessOneOfItsMembersCantPlay() {
        queued(1, 1000, T0);
        queued(2, 1000, T0);
        SquadBook.Group pair = book.tick(T0, online, guildOf, OPEN).getGroups().get(0);
        assertRefused(() -> book.leave(101), "GUILD_SQUAD_BUSY");
        assertRefused(() -> book.close(100), "GUILD_SQUAD_BUSY");
        assertRefused(() -> book.ready(101, false), "GUILD_SQUAD_BUSY");

        SquadBook.Outcome failed = book.failed(pair, Collections.singleton(203L), true);
        assertThat(squads(failed)).containsExactlyInAnyOrder("1:QUEUED:[100, 101, 102, 103, 104]:[100, 101, 102, 103, 104]",
                "2:FORMING:[200, 201, 202, 203, 204]:[200, 201, 202, 204]");
        assertThat(book.tick(T0.plusSeconds(1), online, guildOf, OPEN).getGroups()).isEmpty();

        book.ready(203, true);
        book.queue(200, WAR, 1000, T0.plusSeconds(2));
        pair = book.tick(T0.plusSeconds(2), online, guildOf, OPEN).getGroups().get(0);
        assertThat(pair.getSquads().get(0).getGuildId()).as("the longer wait is Blue").isEqualTo(1);
        assertThat(squads(book.failed(pair, Collections.singleton(100L), false))).as("no room: both form again")
                .containsExactlyInAnyOrder("1:FORMING:[100, 101, 102, 103, 104]:[100, 101, 102, 103, 104]",
                        "2:FORMING:[200, 201, 202, 203, 204]:[200, 201, 202, 203, 204]");
        assertThat(book.of(100).getReady()).as("the opener stays ready").contains(100L);
    }

    @Test
    void aStartThatHangsFormsAgainAfterTwoMinutes() {
        queued(1, 1000, T0);
        queued(2, 1000, T0);
        SquadBook.Group pair = book.tick(T0, online, guildOf, OPEN).getGroups().get(0);
        assertThat(book.tick(T0.plus(SquadBook.STARTING_LIMIT).minusSeconds(1), online, guildOf, OPEN).getOutcome().changed).isEmpty();
        assertThat(book.isStarting(pair)).isTrue();
        assertThat(squads(book.tick(T0.plus(SquadBook.STARTING_LIMIT), online, guildOf, OPEN).getOutcome()))
                .hasSize(2).allMatch(s -> s.contains(":FORMING:"));
        assertThat(book.isStarting(pair)).as("so the start thread stores no match").isFalse();
        assertThat(book.playing(pair, 79, T0).changed).as("a late start finds nobody STARTING").isEmpty();
        assertThat(book.of(100).getState()).isEqualTo("FORMING");
    }

    @Test
    void aPlayingSquadKeepsItsMembersUntilTheMatchEndsAndThenFormsAgain() {
        queued(1, 1000, T0);
        queued(2, 1000, T0);
        SquadBook.Group pair = book.tick(T0, online, guildOf, OPEN).getGroups().get(0);
        assertThat(squads(book.playing(pair, 77, T0))).containsExactlyInAnyOrder(
                "1:PLAYING:[100, 101, 102, 103, 104]:[100, 101, 102, 103, 104]",
                "2:PLAYING:[200, 201, 202, 203, 204]:[200, 201, 202, 203, 204]");
        assertThat(book.of(100).getGuildMatchId()).isEqualTo(77);
        assertRefused(() -> book.join(1, 105), "GUILD_SQUAD_PLAYING");
        assertRefused(() -> book.queue(100, WAR, 1000, T0), "GUILD_SQUAD_PLAYING");
        offline.add(101L);
        book.socketClosed(101, T0);
        moved.put(103L, 9L); // or the guild directory failed to load the guild for a moment
        assertThat(book.tick(T0.plusSeconds(61), online, guildOf, OPEN).getOutcome().gone).as("not while it plays").isEmpty();

        assertThat(squads(book.matchEnded(77))).containsExactlyInAnyOrder("1:FORMING:[100, 101, 102, 103, 104]:[100]",
                "2:FORMING:[200, 201, 202, 203, 204]:[200]");
        assertThat(book.matchEnded(77).changed).as("once").isEmpty();
        assertThat(gone(book.tick(T0.plusSeconds(62), online, guildOf, OPEN).getOutcome())).containsExactly("103:NOT_MEMBER",
                "101:OFFLINE");

        book.ready(102, true);
        moved.put(102L, 9L);
        assertThat(gone(book.tick(T0.plusSeconds(63), online, guildOf, OPEN).getOutcome())).as("left the guild")
                .containsExactly("102:NOT_MEMBER");
    }

    @Test
    void theEndOfTheHoursEmptiesTheQueueAndAnOldPlayingSquadFormsAgain() {
        queued(1, 1000, T0);
        SquadBook.Tick closed = book.tick(T0, online, guildOf, CLOSED);
        assertThat(squads(closed.getOutcome())).containsExactly("1:FORMING:[100, 101, 102, 103, 104]:[100, 101, 102, 103, 104]");

        book.queue(100, WAR, 1000, T0);
        queued(2, 1000, T0);
        SquadBook.Group pair = book.tick(T0, online, guildOf, OPEN).getGroups().get(0);
        book.playing(pair, 78, T0);
        assertThat(book.tick(T0.plus(SquadBook.PLAYING_LIMIT).minusSeconds(1), online, guildOf, OPEN).getOutcome().changed).isEmpty();
        assertThat(squads(book.tick(T0.plus(SquadBook.PLAYING_LIMIT), online, guildOf, OPEN).getOutcome()))
                .as("the end of its match got lost").hasSize(2).allMatch(s -> s.contains(":FORMING:"));
    }

    @Test
    void aChallengeNeedsBothSquadsFullReadyAndOfItsSize() {
        queued(1, 1000, T0);
        book.open(2, 200, 10, T0);
        assertRefused(() -> book.accept(200, 1, 5, T0), "GUILD_SQUAD_NOT_READY");
        book.close(200);
        book.open(2, 200, 5, T0);
        for (long a = 201; a <= 204; a++) {
            book.join(2, a);
            book.ready(a, true);
        }
        assertRefused(() -> book.accept(200, 3, 5, T0), "GUILD_CHALLENGER_NOT_READY");
        assertRefused(() -> book.accept(201, 1, 5, T0), "GUILD_SQUAD_NOT_OPENER");
        assertRefused(() -> book.accept(200, 1, 10, T0), "GUILD_SQUAD_SIZE");
        SquadBook.Group pair = book.accept(200, 1, 5, T0);
        assertThat(pair.getSquads().get(0).getGuildId()).as("who challenged is Blue").isEqualTo(1);
        assertThat(book.of(100).getState()).isEqualTo("STARTING");

        assertThat(squads(book.breakUp(pair.getSquads().get(1).getSquadId()))).isEmpty();
        assertThat(book.of(200)).isNull();
        assertThat(squads(book.failed(pair, Collections.<Long>emptySet(), true))).as("a squad that is gone is skipped")
                .containsExactly("1:QUEUED:[100, 101, 102, 103, 104]:[100, 101, 102, 103, 104]");
    }

    @Test
    void aMemberWithoutASocketLeavesAfter60SecondsUnlessItComesBack() {
        book.open(1, 100, 5, T0);
        book.join(1, 101);
        book.join(1, 102);
        offline.add(101L);
        offline.add(102L);
        book.socketClosed(101, T0);
        book.socketClosed(102, T0);
        book.socketOpened(102);
        offline.remove(102L);
        assertThat(book.tick(T0.plusSeconds(59), online, guildOf, OPEN).getOutcome().gone).isEmpty();
        assertThat(gone(book.tick(T0.plusSeconds(60), online, guildOf, OPEN).getOutcome())).containsExactly("101:OFFLINE");

        offline.add(100L);
        book.socketClosed(100, T0.plusSeconds(60));
        SquadBook.Outcome opener = book.tick(T0.plusSeconds(120), online, guildOf, OPEN).getOutcome();
        assertThat(gone(opener)).as("the opener's leave closes the squad").containsExactly("100:OFFLINE", "102:CLOSED");
        assertThat(book.sizes()).containsExactly(0, 0, 0, 0);
    }

    @Test
    void theClashQueueStartsTheFourSquadsThatWaitedLongestOrThreeWhenTheOldestWaitedAMinute() {
        queued(1, CLASH, 1000, T0);
        queued(2, CLASH, 1000, T0.plusSeconds(1));
        queued(3, WAR, 1000, T0.plusSeconds(1));
        queued(4, CLASH, 1000, T0.plusSeconds(2));
        assertThat(book.of(100).getMode()).isEqualTo(CLASH);
        assertThat(groups(T0.plusSeconds(59))).as("3 squads, the oldest waited 59 s; the war squad is in the other queue").isEmpty();
        SquadBook.Group three = book.tick(T0.plusSeconds(60), online, guildOf, OPEN).getGroups().get(0);
        assertThat(three.getMode()).isEqualTo(CLASH);
        assertThat(three.getSquads()).extracting(SquadBook.Snapshot::getGuildId).as("in the order of their wait").containsExactly(1L, 2L,
                4L);
        assertThat(three.getSquads()).extracting(SquadBook.Snapshot::getState).containsOnly("STARTING");
        assertThat(book.of(300).getState()).isEqualTo("QUEUED");
        book.playing(three, 1, T0.plusSeconds(61));
        assertThat(book.of(100).getState()).isEqualTo("PLAYING");

        Instant t1 = T0.plusSeconds(100);
        for (long guild = 5; guild <= 9; guild++) {
            queued(guild, CLASH, 1000, t1.plusSeconds(guild));
        }
        assertThat(groups(t1.plusSeconds(10))).as("4 at once, the 5th waits").containsExactly("5-6-7-8");
        queued(10, CLASH, 1000, t1.plusSeconds(20));
        queued(11, CLASH, 1000, t1.plusSeconds(30));
        assertThat(groups(t1.plusSeconds(9 + 59))).isEmpty();
        assertThat(groups(t1.plusSeconds(9 + 60))).as("guild 9 waited a minute").containsExactly("9-10-11");

        queued(12, CLASH, 1000, t1.plusSeconds(100));
        assertThat(squads(book.queue(1200, WAR, 1000, t1.plusSeconds(101)))).as("to the other queue").containsExactly(
                "12:QUEUED:[1200, 1201, 1202, 1203, 1204]:[1200, 1201, 1202, 1203, 1204]");
        assertThat(book.of(1200).getMode()).isEqualTo(WAR);
        queued(13, CLASH, 1000, t1.plusSeconds(102));
        SquadBook.Tick warOnly = book.tick(t1.plusSeconds(103), online, guildOf, EnumSet.of(WAR));
        assertThat(squads(warOnly.getOutcome())).as("the clash queue is closed: its squad forms again")
                .containsExactly("13:FORMING:[1300, 1301, 1302, 1303, 1304]:[1300, 1301, 1302, 1303, 1304]");
        assertThat(warOnly.getGroups()).extracting(SquadBook.Group::getMode).as("guilds 3 and 12").containsExactly(WAR);
        assertThat(book.of(1300).getMode()).as("not shown while it forms").isNull();
    }

    @Test
    void aFailedClashStartSendsTheOthersBackToTheClashQueueAndAChallengeSendsAClashSquadBackToItsOwnQueue() {
        for (long guild = 1; guild <= 4; guild++) {
            queued(guild, CLASH, 0, T0.plusSeconds(guild));
        }
        SquadBook.Group four = book.tick(T0.plusSeconds(5), online, guildOf, OPEN).getGroups().get(0);
        assertThat(squads(book.failed(four, Collections.singleton(302L), true))).containsExactlyInAnyOrder(
                "1:QUEUED:[100, 101, 102, 103, 104]:[100, 101, 102, 103, 104]",
                "2:QUEUED:[200, 201, 202, 203, 204]:[200, 201, 202, 203, 204]",
                "3:FORMING:[300, 301, 302, 303, 304]:[300, 301, 303, 304]",
                "4:QUEUED:[400, 401, 402, 403, 404]:[400, 401, 402, 403, 404]");
        assertThat(book.of(100).getMode()).isEqualTo(CLASH);
        assertThat(book.of(100).getQueuedAt()).as("it keeps its place").isEqualTo(T0.plusSeconds(1));
        assertThat(groups(T0.plusSeconds(60))).as("3 left, the oldest waited 59 s").isEmpty();
        SquadBook.Group three = book.tick(T0.plusSeconds(61), online, guildOf, OPEN).getGroups().get(0);
        assertThat(three.getSquads()).extracting(SquadBook.Snapshot::getGuildId).containsExactly(1L, 2L, 4L);
        assertThat(squads(book.failed(three, Collections.<Long>emptySet(), false))).as("no room: all form again").hasSize(3)
                .allMatch(s -> s.contains(":FORMING:"));

        book.queue(100, CLASH, 0, T0.plusSeconds(70));
        queued(5, WAR, 1000, T0.plusSeconds(70));
        SquadBook.Group challenge = book.accept(500, 1, 5, T0.plusSeconds(71));
        assertThat(challenge.getMode()).isEqualTo(WAR);
        assertThat(squads(book.failed(challenge, Collections.singleton(501L), true))).containsExactlyInAnyOrder(
                "1:QUEUED:[100, 101, 102, 103, 104]:[100, 101, 102, 103, 104]",
                "5:FORMING:[500, 501, 502, 503, 504]:[500, 502, 503, 504]");
        assertThat(book.of(100).getMode()).as("its own queue, not the war's").isEqualTo(CLASH);
        assertThat(book.of(100).getQueuedAt()).isEqualTo(T0.plusSeconds(70));
    }

    @Test
    void aStartThatEndsAfterItsSquadsStartedAgainTouchesNoneOfThem() {
        queued(1, 1000, T0);
        queued(2, 1000, T0);
        SquadBook.Group first = book.tick(T0, online, guildOf, OPEN).getGroups().get(0);
        Instant later = T0.plus(SquadBook.STARTING_LIMIT);
        assertThat(squads(book.tick(later, online, guildOf, OPEN).getOutcome())).as("the start hangs").hasSize(2);
        book.queue(100, WAR, 1000, later);
        book.queue(200, WAR, 1000, later);
        SquadBook.Group second = book.tick(later, online, guildOf, OPEN).getGroups().get(0);
        assertThat(second.getStart()).isGreaterThan(first.getStart());

        assertThat(book.failed(first, Collections.singleton(101L), true).changed).as("the first start fails late").isEmpty();
        assertThat(book.playing(first, 80, later).changed).isEmpty();
        assertThat(book.of(100).getState()).isEqualTo("STARTING");
        assertThat(book.of(100).getReady()).as("nobody lost its ready").contains(101L);
        assertThat(squads(book.playing(second, 81, later))).hasSize(2).allMatch(s -> s.contains(":PLAYING:"));
        assertThat(book.of(200).getGuildMatchId()).isEqualTo(81);
    }

    // ---------------------------------------------------------------- helpers

    @Test
    void aTournamentSquadHasNoOpenerTakesOnlyItsRosterAndStartsWithTheOtherGuildsWhenBothAreFullAndReady() {
        queued(1, 1000, T0.minusSeconds(200));
        SquadBook.Outcome first = opened(1, 1, GAME);
        assertThat(gone(first)).as("the queued squad closes for it").containsExactly("100:CONTEST", "101:CONTEST", "102:CONTEST",
                "103:CONTEST", "104:CONTEST");
        assertThat(first.ended.values()).containsExactly(1L);
        assertThat(squads(first)).containsExactly("1:FORMING:[]:[]");
        assertThat(opened(1, 1, GAME).changed).as("again: nothing").isEmpty();
        SquadBook.Snapshot squad = book.ofGuild(1);
        assertThat(squad.getOpener()).isZero();
        assertThat(squad.getGame()).isEqualTo(GAME);
        assertThat(squad.getDueAt()).isEqualTo(T0);
        book.join(1, 100);
        TournamentGames.Opening later = new TournamentGames.Opening(1, GAME, 1, 5, opening(1, 1, GAME).getRoster(), T0.plusSeconds(600),
                T0.plusSeconds(720), 3);
        assertThat(squads(book.openForTournament(later, T0))).as("the same game at a new time (a replay)")
                .containsExactly("1:FORMING:[100]:[]");
        assertThat(book.ofGuild(1).getDueAt()).isEqualTo(T0.plusSeconds(600));
        book.openForTournament(opening(1, 1, GAME), T0);
        book.leave(100);

        assertRefused(() -> book.join(1, 106), "GUILD_SQUAD_ROSTER");
        for (long a = 100; a <= 104; a++) {
            book.join(1, a);
        }
        assertRefused(() -> book.join(1, 105), "GUILD_SQUAD_FULL");
        assertRefused(() -> book.close(100), "GUILD_SQUAD_NOT_OPENER");
        assertRefused(() -> book.queue(100, WAR, 1000, T0), "GUILD_SQUAD_NOT_OPENER");
        assertRefused(() -> book.kick(100, 104), "GUILD_SQUAD_NOT_OPENER");
        assertRefused(() -> book.kickFromTournament(1, 100, 100), "VALIDATION_FAILED");
        assertThat(gone(book.kickFromTournament(1, 100, 104))).as("a leader makes room for the substitute")
                .containsExactly("104:KICKED");
        book.join(1, 105);
        readyAll(100, 101, 102, 103);
        opened(2, 2, GAME);
        for (long a = 200; a <= 204; a++) {
            book.join(2, a);
            book.ready(a, true);
        }
        assertThat(groups(T0.minusSeconds(150))).as("one not ready").isEmpty();
        book.ready(105, true);

        List<SquadBook.Group> started = book.tick(T0.minusSeconds(140), online, guildOf, CLOSED).getGroups();
        assertThat(started).as("the queue hours don't matter").hasSize(1);
        SquadBook.Group group = started.get(0);
        assertThat(group.getGame()).isEqualTo(GAME);
        assertThat(group.getMode()).isEqualTo(WAR);
        assertThat(group.getSquads()).extracting(SquadBook.Snapshot::getGuildId).as("side A first").containsExactly(1L, 2L);
        assertRefused(() -> book.leave(101), "GUILD_SQUAD_BUSY");
        assertThat(book.openForTournament(opening(1, 1, new TournamentGames.Key(9, 2, 0, 1)), T0)).as("it starts: later").isNull();
        book.playing(group, 55, T0);
        assertThat(book.closeTournament(9, Collections.<TournamentGames.Key>emptySet()).ended).as("not while it plays").isEmpty();

        SquadBook.Outcome ended = book.matchEnded(55);
        assertThat(ended.ended.values()).as("the next game gets new squads").containsExactlyInAnyOrder(1L, 2L);
        assertThat(gone(ended)).hasSize(10).allMatch(g -> g.endsWith(":CONTEST"));
        assertThat(book.sizes()).containsExactly(0, 0, 0, 0);
    }

    @Test
    void fromTheirFewerTimeBothTournamentSquadsStartWithTheirReadyMembersAndAFailedStartWaitsBeforeTheNext() {
        opened(1, 1, GAME);
        opened(2, 2, GAME);
        for (long a : new long[] {100, 101, 102, 200, 201, 202}) {
            book.join(a / 100, a);
            book.ready(a, true);
        }
        book.join(1, 103);
        Instant fewer = T0.plus(Duration.ofMinutes(2));
        assertThat(groups(fewer.minusSeconds(1))).isEmpty();
        SquadBook.Group group = book.tick(fewer, online, guildOf, OPEN).getGroups().get(0);
        assertThat(group.getSquads().get(0).getReady()).as("the ready ones start").containsExactly(100L, 101L, 102L);

        assertThat(squads(book.failed(group, Collections.singleton(102L), false))).as("nobody stays ready for an opener")
                .containsExactlyInAnyOrder("1:FORMING:[100, 101, 102, 103]:[100, 101]", "2:FORMING:[200, 201, 202]:[200, 201, 202]");
        book.ready(102, true);
        assertThat(groups(fewer.plus(SquadBook.TOURNAMENT_RETRY).minusSeconds(1))).as("not at once again").isEmpty();
        assertThat(groups(fewer.plus(SquadBook.TOURNAMENT_RETRY))).containsExactly("1-2");
    }

    @Test
    void aTournamentClosesTheSquadsOfOtherGamesAndReadsTheirReadiness() {
        TournamentGames.Key other = new TournamentGames.Key(9, 1, 1, 1);
        opened(1, 1, GAME);
        opened(2, 2, GAME);
        opened(3, 1, other);
        opened(4, 2, other);
        for (long a : new long[] {100, 101, 300}) {
            book.join(a / 100, a);
            book.ready(a, true);
        }
        assertThat(book.readyFor(1, GAME)).isEqualTo(2);
        assertThat(book.readyFor(1, other)).isZero();
        assertThat(book.readyFor(5, GAME)).isZero();
        assertThat(book.tournaments()).containsExactly(9L);

        SquadBook.Outcome closed = book.closeTournament(9, Collections.singleton(GAME));
        assertThat(closed.ended.values()).containsExactlyInAnyOrder(3L, 4L);
        assertThat(gone(closed)).containsExactly("300:CONTEST");
        queued(5, 1000, T0);
        assertThat(squads(book.unqueueGuild(5))).as("a check-in").containsExactly(
                "5:FORMING:[500, 501, 502, 503, 504]:[500, 501, 502, 503, 504]");
        assertThat(book.unqueueGuild(5).changed).isEmpty();

        Instant limit = T0.plus(Duration.ofMinutes(2)).plus(SquadBook.TOURNAMENT_LIMIT);
        assertThat(book.tick(limit.minusSeconds(1), online, guildOf, OPEN).getOutcome().ended).isEmpty();
        assertThat(book.tick(limit, online, guildOf, OPEN).getOutcome().ended.values()).as("the tournament stopped looking after them")
                .containsExactlyInAnyOrder(1L, 2L);
        assertThat(book.tournaments()).isEmpty();
    }

    /** Guild g's squad for the game on this side; its roster g00–g05, due at T0, 3 of 5 may start from T0 + 2 min. */
    private SquadBook.Outcome opened(long guild, int team, TournamentGames.Key key) {
        return book.openForTournament(opening(guild, team, key), T0.minus(Duration.ofMinutes(3)));
    }

    private static TournamentGames.Opening opening(long guild, int team, TournamentGames.Key key) {
        List<Long> roster = new ArrayList<>();
        for (long a = guild * 100; a <= guild * 100 + 5; a++) {
            roster.add(a);
        }
        return new TournamentGames.Opening(guild, key, team, 5, roster, T0, T0.plus(Duration.ofMinutes(2)), 3);
    }

    /** Guild g's full squad of 5 (accounts g00–g04), everybody ready, in the war queue at this rating. */
    private void queued(long guild, int rating, Instant at) {
        queued(guild, WAR, rating, at);
    }

    /** Guild g's full squad of 5 (accounts g00–g04), everybody ready, in the queue of the mode. */
    private void queued(long guild, Mode mode, int rating, Instant at) {
        long opener = guild * 100;
        book.open(guild, opener, 5, at);
        for (long a = opener + 1; a <= opener + 4; a++) {
            book.join(guild, a);
            book.ready(a, true);
        }
        book.queue(opener, mode, rating, at);
    }

    private void readyAll(long... accounts) {
        for (long a : accounts) {
            book.ready(a, true);
        }
    }

    /** "guild-guild-…" of the groups that start now, in team order (Blue first). */
    private List<String> groups(Instant now) {
        return book.tick(now, online, guildOf, OPEN).getGroups().stream()
                .map(p -> p.getSquads().stream().map(q -> Long.toString(q.getGuildId())).collect(Collectors.joining("-")))
                .collect(Collectors.toList());
    }

    /** "guild:state:members:ready" of the changed squads. */
    private static List<String> squads(SquadBook.Outcome outcome) {
        return outcome.changed.values().stream()
                .map(s -> s.getGuildId() + ":" + s.getState() + ":" + s.getMembers() + ":" + s.getReady()).collect(Collectors.toList());
    }

    private static List<String> gone(SquadBook.Outcome outcome) {
        return outcome.gone.stream().map(g -> g.getAccountId() + ":" + g.getReason()).collect(Collectors.toList());
    }

    private static void assertRefused(Executable call, String code) {
        assertThatThrownBy(call::execute).isInstanceOf(ApiException.class).extracting(e -> ((ApiException) e).getCode()).isEqualTo(code);
    }
}
