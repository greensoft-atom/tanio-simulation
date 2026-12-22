package io.tanio.player.payment.application;

import io.tanio.common.data.JobRunner;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.IntervalTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.stereotype.Component;

/** A callback can be lost. So open orders are asked about regularly (tanio.payment.verify-every); the result is on the status page. */
@Component
@RequiredArgsConstructor
class PaymentVerifyJob implements SchedulingConfigurer {

    private final JobRunner jobs;
    private final PaymentService payments;
    private final PaymentSettings config;

    @Override
    public void configureTasks(ScheduledTaskRegistrar tasks) {
        long every = config.getVerifyEvery().toMillis();
        tasks.addFixedDelayTask(new IntervalTask(this::run, every, every));
    }

    void run() {
        jobs.run("payment-verify", Duration.ofMinutes(10), payments::verifyOpenOrders);
    }
}
