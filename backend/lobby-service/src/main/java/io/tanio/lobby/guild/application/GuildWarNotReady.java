package io.tanio.lobby.guild.application;

import io.tanio.common.error.ApiException;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/** A guild match can't start (guild-battles.md §3): these starters can't play now, so nobody plays. */
@Getter
public class GuildWarNotReady extends ApiException {

    private final List<Long> accountIds;

    public GuildWarNotReady(List<Long> accountIds, String why) {
        super(HttpStatus.CONFLICT, "GUILD_WAR_NOT_READY", why + ": not ready " + accountIds);
        this.accountIds = new ArrayList<>(accountIds);
    }
}
