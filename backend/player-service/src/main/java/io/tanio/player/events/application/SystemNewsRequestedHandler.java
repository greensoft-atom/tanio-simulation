package io.tanio.player.events.application;

import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.common.events.SystemNewsRequested;
import io.tanio.player.liveops.application.NewsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** A service → player: a news post of the system (liveops.md §4, D181), once per source key. Players see it within 60 s. */
@Slf4j
@Component
@RequiredArgsConstructor
class SystemNewsRequestedHandler implements EventHandler<SystemNewsRequested> {

    private final NewsService news;

    @Override
    public Class<SystemNewsRequested> type() {
        return SystemNewsRequested.class;
    }

    @Override
    public void handle(Event event, SystemNewsRequested data) {
        if (!news.fromSystem(data)) {
            log.info("System news {} exists already or is over: event {} changes nothing", data.getSourceKey(), event.getEventId());
        }
    }
}
