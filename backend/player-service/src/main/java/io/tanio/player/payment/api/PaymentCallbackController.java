package io.tanio.player.payment.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.player.payment.application.PaymentCallbacks;
import io.tanio.player.payment.domain.PaymentOutcome;
import java.util.Collections;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Only for the payment API, server to server. No login: the signature protects it (PublicPaths in PlayerConfig). The
 * body is read as text, because the signature is made over its exact bytes.
 */
@Tag(name = "payment: callback")
@RestController
@RequiredArgsConstructor
public class PaymentCallbackController {

    private final PaymentCallbacks callbacks;

    @Operation(summary = "Only for the payment API: an order was paid, failed or refunded. Signed with X-Timestamp and X-Signature")
    @PostMapping("/api/v1/payments/callback")
    Map<String, PaymentOutcome> callback(@RequestHeader(name = "X-Timestamp", required = false) String timestamp,
            @RequestHeader(name = "X-Signature", required = false) String signature, @RequestBody String body) {
        return Collections.singletonMap("outcome", callbacks.receive(timestamp, signature, body));
    }
}
