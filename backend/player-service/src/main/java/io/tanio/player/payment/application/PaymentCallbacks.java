package io.tanio.player.payment.application;

import io.tanio.common.data.Json;
import io.tanio.common.data.Sha256;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.player.payment.domain.PaymentEvent;
import io.tanio.player.payment.domain.PaymentOutcome;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Messages that the payment API sends us (docs/backend/economy-and-shop.md, section 3). Nobody logs in for them, so the
 * signature is the only protection: HMAC-SHA256 over "timestamp.body" with the shared secret.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentCallbacks {

    private final PaymentRecorder recorder;
    private final PaymentSettings config;
    private final Transactions transactions;
    private final Json json;
    private final Clock clock;

    /**
     * @param timestamp seconds since 1970, header X-Timestamp
     * @param signature hex, header X-Signature
     * @param body      exactly as it arrived: the signature is made over these bytes
     * @return what the message changed. The answer is 200 also for a message that changes nothing, so the API stops sending it
     */
    public PaymentOutcome receive(String timestamp, String signature, String body) {
        if (!isSigned(timestamp, signature, body)) {
            log.warn("Payment callback refused: wrong signature or too old");
            throw new ApiException(HttpStatus.UNAUTHORIZED, "PAYMENT_BAD_SIGNATURE", "Wrong signature, or the timestamp is too old");
        }
        PaymentResult result = read(body);
        return transactions.run(() -> recorder.record(result, PaymentEvent.Source.CALLBACK, body));
    }

    private boolean isSigned(String timestamp, String signature, String body) {
        String secret = config.getCallbackSecret();
        if (secret.isEmpty() || timestamp == null || signature == null || !timestamp.matches("\\d{1,12}")) {
            return false;
        }
        Duration age = Duration.between(Instant.ofEpochSecond(Long.parseLong(timestamp)), clock.instant()).abs();
        String expected = Sha256.hmac(secret, timestamp + "." + body);
        return age.compareTo(config.getCallbackMaxAge()) <= 0
                // the same time for every wrong signature, so nobody can find the right one letter by letter
                && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signature.toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    private PaymentResult read(String body) {
        PaymentResult result;
        try {
            result = json.read(body, PaymentResult.class);
        } catch (IllegalArgumentException e) {
            throw badMessage("not the JSON of a payment result");
        }
        String problem = result.getStatus() == PaymentResult.Status.PENDING ? "PENDING isn't sent as a callback" : result.problem();
        if (problem != null) {
            throw badMessage(problem);
        }
        return result;
    }

    private static ApiException badMessage(String problem) {
        log.warn("Payment callback refused: {}", problem);
        return new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_BAD_MESSAGE", problem);
    }
}
