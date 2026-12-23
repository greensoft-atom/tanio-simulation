package io.tanio.lobby.live.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tanio.common.error.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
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

/** Guild War squads in memory (guild-battles.md §4, D175): forming, the queue and its matcher, a start, its failure, the match end. */
class SquadBookTest {

    private static final Instant T0 = Instant.parse("2026-12-23T19:00:00Z");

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
        assertRefused(() -> book.queue(100, 1000, T0), "GUILD_SQUAD_NOT_READY");

        SquadBook.Outcome kicked = book.kick(100, 104);
        assertThat(gone(kicked)).containsExactly("104:KICKED");
        assertThat(book.of(104)).isNull();
        book.join(1, 105);
        readyAll(100, 101, 102, 103, 105);
        assertThat(squads(book.queue(100, 1000, T0)))
                .containsExactly("1:QUEUED:[100, 101, 102, 103, 105]:[100, 101, 102, 103, 105]");
        assertRefused(() -> book.join(1, 106), "GUILD_SQUAD_BUSY");

        assertThat(squads(book.ready(102, false))).as("not ready: out of the queue").containsExactly(
                "1:FORMING:[100, 101, 102, 103, 105]:[100, 101, 103, 105]");
        book.ready(102, true);
        book.queue(100, 1000, T0);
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
        assertThat(pairs(T0.plusSeconds(14))).as("gaps 300, 130 and 170: more than 100").isEmpty();
        assertThat(pairs(T0.plusSeconds(15))).as("15 s of the longer wait: 150").containsExactly("1-3");
        assertThat(book.of(100).getState()).isEqualTo("STARTING");
        assertThat(pairs(T0.plusSeconds(30))).as("one squad left").isEmpty();

        queued(4, 2000, T0.plusSeconds(30));
        assertThat(pairs(T0.plusSeconds(124))).as("squad 2 waited 119 s: 450").isEmpty();
        assertThat(pairs(T0.plusSeconds(125))).as("any gap after 2 min").containsExactly("2-4");
        assertThat(SquadBook.allowedGap(Duration.ZERO)).isEqualTo(100);
        assertThat(SquadBook.allowedGap(Duration.ofSeconds(44))).isEqualTo(200);
        assertThat(SquadBook.allowedGap(Duration.ofMinutes(2))).isEqualTo(Long.MAX_VALUE);
    }

    @Test
    void aFailedStartSendsBackAQueuedSquadUnlessOneOfItsMembersCantPlay() {
        queued(1, 1000, T0);
        queued(2, 1000, T0);
        SquadBook.Pair pair = book.tick(T0, online, guildOf, true).getPairs().get(0);
        assertRefused(() -> book.leave(101), "GUILD_SQUAD_BUSY");
        assertRefused(() -> book.close(100), "GUILD_SQUAD_BUSY");
        assertRefused(() -> book.ready(101, false), "GUILD_SQUAD_BUSY");

        SquadBook.Outcome failed = book.failed(pair, Collections.singleton(203L), true);
        assertThat(squads(failed)).containsExactlyInAnyOrder("1:QUEUED:[100, 101, 102, 103, 104]:[100, 101, 102, 103, 104]",
                "2:FORMING:[200, 201, 202, 203, 204]:[200, 201, 202, 204]");
        assertThat(book.tick(T0.plusSeconds(1), online, guildOf, true).getPairs()).isEmpty();

        book.ready(203, true);
        book.queue(200, 1000, T0.plusSeconds(2));
        pair = book.tick(T0.plusSeconds(2), online, guildOf, true).getPairs().get(0);
        assertThat(pair.getBlue().getGuildId()).as("the longer wait is Blue").isEqualTo(1);
        assertThat(squads(book.failed(pair, Collections.singleton(100L), false))).as("no room: both form again")
                .containsExactlyInAnyOrder("1:FORMING:[100, 101, 102, 103, 104]:[100, 101, 102, 103, 104]",
                        "2:FORMING:[200, 201, 202, 203, 204]:[200, 201, 202, 203, 204]");
        assertThat(book.of(100).getReady()).as("the opener stays ready").contains(100L);
    }

    @Test
    void aStartThatHangsFormsAgainAfterTwoMinutes() {
        queued(1, 1000, T0);
        queued(2, 1000, T0);
        SquadBook.Pair pair = book.tick(T0, online, guildOf, true).getPairs().get(0);
        assertThat(book.tick(T0.plus(SquadBook.STARTING_LIMIT).minusSeconds(1), online, guildOf, true).getOutcome().changed).isEmpty();
        assertThat(squads(book.tick(T0.plus(SquadBook.STARTING_LIMIT), online, guildOf, true).getOutcome()))
                .hasSize(2).allMatch(s -> s.contains(":FORMING:"));
        assertThat(book.playing(pair, 79, T0).changed).as("a late start finds nobody STARTING").isEmpty();
        assertThat(book.of(100).getState()).isEqualTo("FORMING");
    }

    @Test
    void aPlayingSquadKeepsItsMembersUntilTheMatchEndsAndThenFormsAgain() {
        queued(1, 1000, T0);
        queued(2, 1000, T0);
        SquadBook.Pair pair = book.tick(T0, online, guildOf, true).getPairs().get(0);
        assertThat(squads(book.playing(pair, 77, T0))).containsExactlyInAnyOrder(
                "1:PLAYING:[100, 101, 102, 103, 104]:[100, 101, 102, 103, 104]",
                "2:PLAYING:[200, 201, 202, 203, 204]:[200, 201, 202, 203, 204]");
        assertThat(book.of(100).getGuildMatchId()).isEqualTo(77);
        assertRefused(() -> book.join(1, 105), "GUILD_SQUAD_PLAYING");
        assertRefused(() -> book.queue(100, 1000, T0), "GUILD_SQUAD_PLAYING");
        offline.add(101L);
        book.socketClosed(101, T0);
        moved.put(103L, 9L); // or the guild directory failed to load the guild for a moment
        assertThat(book.tick(T0.plusSeconds(61), online, guildOf, true).getOutcome().gone).as("not while it plays").isEmpty();

        assertThat(squads(book.matchEnded(77))).containsExactlyInAnyOrder("1:FORMING:[100, 101, 102, 103, 104]:[100]",
                "2:FORMING:[200, 201, 202, 203, 204]:[200]");
        assertThat(book.matchEnded(77).changed).as("once").isEmpty();
        assertThat(gone(book.tick(T0.plusSeconds(62), online, guildOf, true).getOutcome())).containsExactly("103:NOT_MEMBER",
                "101:OFFLINE");

        book.ready(102, true);
        moved.put(102L, 9L);
        assertThat(gone(book.tick(T0.plusSeconds(63), online, guildOf, true).getOutcome())).as("left the guild")
                .containsExactly("102:NOT_MEMBER");
    }

    @Test
    void theEndOfTheHoursEmptiesTheQueueAndAnOldPlayingSquadFormsAgain() {
        queued(1, 1000, T0);
        SquadBook.Tick closed = book.tick(T0, online, guildOf, false);
        assertThat(squads(closed.getOutcome())).containsExactly("1:FORMING:[100, 101, 102, 103, 104]:[100, 101, 102, 103, 104]");

        book.queue(100, 1000, T0);
        queued(2, 1000, T0);
        SquadBook.Pair pair = book.tick(T0, online, guildOf, true).getPairs().get(0);
        book.playing(pair, 78, T0);
        assertThat(book.tick(T0.plus(SquadBook.PLAYING_LIMIT).minusSeconds(1), online, guildOf, true).getOutcome().changed).isEmpty();
        assertThat(squads(book.tick(T0.plus(SquadBook.PLAYING_LIMIT), online, guildOf, true).getOutcome()))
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
        SquadBook.Pair pair = book.accept(200, 1, 5, T0);
        assertThat(pair.getBlue().getGuildId()).as("who challenged is Blue").isEqualTo(1);
        assertThat(book.of(100).getState()).isEqualTo("STARTING");

        assertThat(squads(book.breakUp(pair.getRed().getSquadId()))).isEmpty();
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
        assertThat(book.tick(T0.plusSeconds(59), online, guildOf, true).getOutcome().gone).isEmpty();
        assertThat(gone(book.tick(T0.plusSeconds(60), online, guildOf, true).getOutcome())).containsExactly("101:OFFLINE");

        offline.add(100L);
        book.socketClosed(100, T0.plusSeconds(60));
        SquadBook.Outcome opener = book.tick(T0.plusSeconds(120), online, guildOf, true).getOutcome();
        assertThat(gone(opener)).as("the opener's leave closes the squad").containsExactly("100:OFFLINE", "102:CLOSED");
        assertThat(book.sizes()).containsExactly(0, 0, 0, 0);
    }

    // ---------------------------------------------------------------- helpers

    /** Guild g's full squad of 5 (accounts g00–g04), everybody ready, queued at this rating. */
    private void queued(long guild, int rating, Instant at) {
        long opener = guild * 100;
        book.open(guild, opener, 5, at);
        for (long a = opener + 1; a <= opener + 4; a++) {
            book.join(guild, a);
            book.ready(a, true);
        }
        book.queue(opener, rating, at);
    }

    private void readyAll(long... accounts) {
        for (long a : accounts) {
            book.ready(a, true);
        }
    }

    /** "blueGuild-redGuild" of the pairs that start now. */
    private List<String> pairs(Instant now) {
        return book.tick(now, online, guildOf, true).getPairs().stream()
                .map(p -> p.getBlue().getGuildId() + "-" + p.getRed().getGuildId()).collect(Collectors.toList());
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
