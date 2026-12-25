package io.tanio.lobby.contest.application;

import io.tanio.game.data.Mode;
import io.tanio.lobby.contest.domain.Bracket;
import io.tanio.lobby.contest.domain.BracketStatus;
import io.tanio.lobby.contest.domain.Contest;
import io.tanio.lobby.contest.domain.ContestBracketRepository;
import io.tanio.lobby.contest.domain.ContestEntryRepository;
import io.tanio.lobby.contest.domain.ContestEntryStatus;
import io.tanio.lobby.contest.domain.ContestRepository;
import io.tanio.lobby.contest.domain.ContestStatus;
import io.tanio.lobby.contest.domain.ContestType;
import io.tanio.lobby.contest.domain.TournamentRules;
import io.tanio.lobby.game.application.GameSwitchSettings;
import io.tanio.lobby.game.application.RoomReserve;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

/**
 * The room reserve for tournament games (guild-battles.md §5.3, D188), counted in each run of the engine: the games that need a new
 * room within contest.room-reserve-minutes (10). They are the slots of running tournaments whose next game is due by then and has
 * no room yet, also a slot that waits for the winner of a game that plays (the room of a guild match closes at its end, and another
 * mode could take its place), and the first round of a tournament whose seating comes: its checked-in guilds (at most max_guilds)
 * minus half its bracket, as the top seeds get a bye. Nothing while Guild War is switched off: no tournament game starts then. The
 * room choice keeps that many rooms free ({@link RoomReserve}).
 */
@Component
@RequiredArgsConstructor
class TournamentReserve {

    private static final List<BracketStatus> NO_ROOM_YET = Arrays.asList(BracketStatus.WAITING, BracketStatus.DUE);
    /** More tournaments in registration than this, starting within minutes, aren't made by an admin. */
    private static final int REGISTRATIONS = 100;

    private final ContestRepository contests;
    private final ContestBracketRepository brackets;
    private final ContestEntryRepository entries;
    private final ContestSettings settings;
    private final GameSwitchSettings switches;
    private final RoomReserve reserve;

    /** @return the rooms held now */
    int count(Instant now) {
        Duration ahead = settings.roomReserve();
        long rooms = 0;
        if (!ahead.isZero() && switches.isOpen(Mode.GUILD_WAR)) {
            Instant until = now.plus(ahead);
            rooms += brackets.countGamesDueBy(ContestStatus.RUNNING, NO_ROOM_YET, until);
            for (Contest c : contests.findByTypeAndStatusAndStartsAtLessThanEqualOrderByStartsAt(ContestType.TOURNAMENT,
                    ContestStatus.REGISTRATION, until, PageRequest.of(0, REGISTRATIONS))) {
                int seated = (int) Math.min(entries.countByContestIdAndStatus(c.getId(), ContestEntryStatus.CHECKED_IN), c.getMaxGuilds());
                if (seated >= TournamentRules.MIN_GUILDS) {
                    rooms += seated - Bracket.size(seated) / 2;
                }
            }
        }
        int held = (int) Math.min(rooms, Integer.MAX_VALUE);
        reserve.hold(held, now);
        return held;
    }
}
