package io.tanio.identity.account.application;

import io.tanio.common.data.JobRunner;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Ends bans whose time is over. */
@Component
@RequiredArgsConstructor
class BanExpiryJob {

    private static final int EVERY_MINUTE = 60_000;

    private final JobRunner jobs;
    private final AccountService accounts;

    @Scheduled(initialDelay = EVERY_MINUTE, fixedDelay = EVERY_MINUTE)
    void run() {
        jobs.run("ban-expiry", Duration.ofMinutes(5), () -> accounts.endExpiredBans() + " bans ended");
    }
}
