package io.tanio.player.liveops.application;

import io.tanio.player.liveops.domain.PlayerLoginCalendar;
import io.tanio.player.liveops.domain.PlayerLoginCalendarRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LoginCalendarService {

    private final PlayerLoginCalendarRepository calendars;

    /** Part of the transaction that creates a player. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void start(Long accountId) {
        calendars.save(PlayerLoginCalendar.start(accountId));
    }

    /** The player's calendar; made if it is missing (a player of an older database). The player is locked by the caller. */
    @Transactional(propagation = Propagation.MANDATORY)
    public PlayerLoginCalendar of(Long accountId) {
        return calendars.findById(accountId).orElseGet(() -> calendars.save(PlayerLoginCalendar.start(accountId)));
    }
}
