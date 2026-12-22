package io.tanio.lobby.play.application;

import io.tanio.common.error.ApiException;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/** party.play (lobby.md §10): these members can't play now, so nobody plays. */
@Getter
public class PartyNotReady extends ApiException {

    private final List<Long> accountIds;

    PartyNotReady(List<Long> accountIds) {
        super(HttpStatus.CONFLICT, "PARTY_NOT_READY",
                "Every member needs the lobby open, no game running and the same game data: not ready " + accountIds);
        this.accountIds = new ArrayList<>(accountIds);
    }
}
