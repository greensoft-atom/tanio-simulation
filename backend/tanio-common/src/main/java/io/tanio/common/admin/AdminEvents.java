package io.tanio.common.admin;

import io.tanio.common.error.ApiException;
import io.tanio.common.events.Outbox;
import io.tanio.common.events.OutboxEntry;
import io.tanio.common.web.PageResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

/** Shows the events for other services and sends a refused one again. */
@RequiredArgsConstructor
public class AdminEvents {

    private final Outbox outbox;
    private final AdminAudit audit;

    public PageResponse<OutboxEntry> find(OutboxEntry.Status status, Long cursor, int limit) {
        List<OutboxEntry> rows = outbox.find(status, cursor, limit + 1);
        return PageResponse.of(rows, limit, OutboxEntry::getId);
    }

    @Transactional
    public OutboxEntry sendAgain(AdminCall by, Long id) {
        OutboxEntry entry = outbox.sendAgain(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "There's no event " + id + " with the status DEAD"));
        audit.write(by, "EVENT_RETRY", "EVENT", id, "type", entry.getType(), "aggregateId", entry.getAggregateId());
        return entry;
    }
}
