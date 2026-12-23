package io.tanio.lobby;

import io.tanio.lobby.guild.application.GuildFees;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import lombok.Value;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;

/** The fee call to player-service in memory: paid, unless a test makes it refuse or not answer. */
@Primary
@TestComponent
public class FakeGuildFees implements GuildFees {

    public final List<Call> calls = new CopyOnWriteArrayList<>();
    public volatile FeeAnswer answer = FeeAnswer.PAID;
    /** Set: a call waits for it, so a test can do something while a fee call is under way. */
    public volatile CountDownLatch release;
    /** One permit per call that started. */
    public final Semaphore started = new Semaphore(0);

    public void reset() {
        calls.clear();
        answer = FeeAnswer.PAID;
        release = null;
        started.drainPermits();
    }

    public void refuse(HttpStatus status, String code) {
        answer = FeeAnswer.refused(status, code, "refused by the test");
    }

    public void silent() {
        answer = FeeAnswer.UNKNOWN;
    }

    @Override
    public FeeAnswer pay(long accountId, long guildId, long blue, String name, String tag) {
        calls.add(new Call(accountId, guildId, blue, name, tag));
        started.release();
        CountDownLatch wait = release;
        if (wait != null) {
            try {
                wait.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return answer;
    }

    @Value
    public static class Call {
        long accountId;
        long guildId;
        long blue;
        String name;
        String tag;
    }
}
