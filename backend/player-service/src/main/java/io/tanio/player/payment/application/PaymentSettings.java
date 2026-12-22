package io.tanio.player.payment.application;

import java.time.Duration;
import javax.validation.constraints.Min;
import javax.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** tanio.payment in application.yml; the secret is in tanio.properties. The switch for admins is the setting payment.enabled. */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties("tanio.payment")
public class PaymentSettings {

    /** none = no payments. stub = test payments without money, only with tanio.environment=dev. Later: the real API. */
    @Pattern(regexp = "none|stub", message = "none or stub")
    private String gateway = "none";
    /** Signs the callbacks of the payment API. Empty: every callback is refused. */
    private String callbackSecret = "";
    /** A callback older than this is refused, so a recorded one can't be sent again later. */
    private Duration callbackMaxAge = Duration.ofMinutes(5);
    /** After this time the order is EXPIRED, if nothing came. A payment that comes later still counts. */
    private Duration orderLifetime = Duration.ofMinutes(30);
    /** How often the job runs. */
    private Duration verifyEvery = Duration.ofMinutes(1);
    /** The job asks the payment API about orders that are open for longer than this. */
    private Duration verifyAfter = Duration.ofMinutes(2);
    /** Orders that the job asks about in one run. */
    @Min(1)
    private int verifyBatch = 100;
    /** Open orders of one player at the same time, against a client that makes orders without end. */
    @Min(1)
    private int maxOpenOrders = 5;

    public boolean hasGateway() {
        return !gateway.equals("none");
    }
}
