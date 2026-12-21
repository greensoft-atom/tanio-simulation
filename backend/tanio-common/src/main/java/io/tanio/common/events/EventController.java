package io.tanio.common.events;

import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Only for our own services: ApiSecurityConfig checks the internal token, and nginx blocks the path from outside. */
@Hidden
@RestController
@RequiredArgsConstructor
public class EventController {

    static final String PATH = "/internal/events";

    private final EventInbox inbox;

    @PostMapping(PATH)
    EventReceipt receive(@RequestBody EventList request) {
        return inbox.receive(request.getEvents());
    }
}
