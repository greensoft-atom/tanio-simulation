package io.tanio.common.admin;

import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.common.events.Outbox;
import io.tanio.common.events.OutboxEntry;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** Shows the events for other services and sends a refused one again. */
@RequiredArgsConstructor
public class AdminEvents {

    private final Outbox outbox;
    private final AdminAudit audit;
    private final Transactions transactions;

    public PageResponse<OutboxEntry> find(OutboxEntry.Status status, PageQuery page) {
        return outbox.find(status, page);
    }

    public OutboxEntry sendAgain(AdminCall by, Long id) {
        return transactions.run(() -> {
            OutboxEntry entry = outbox.sendAgain(id).orElseThrow(() ->
                    new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "There's no event " + id + " with the status DEAD"));
            audit.write(by, "EVENT_RETRY", "EVENT", id, "type", entry.getType(), "aggregateId", entry.getAggregateId());
            return entry;
        });
    }
}
