package io.tanio.player.payment.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.security.CurrentAccount;
import io.tanio.player.payment.application.OrderResult;
import io.tanio.player.payment.application.OrderStarted;
import io.tanio.player.payment.application.PaymentService;
import io.tanio.player.payment.application.ProductList;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Buying gems with real money. The rules for the client are in docs/backend/http-api.md. */
@Tag(name = "payment")
@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService payments;

    @Operation(summary = "The gem packs. available = false: buying is switched off at the moment")
    @GetMapping("/products")
    ProductList products() {
        return payments.products();
    }

    @Operation(summary = "Order a gem pack. Open paymentUrl; nothing is paid before that")
    @PostMapping("/orders")
    OrderStarted order(@CurrentAccount Long accountId, @Valid @RequestBody OrderRequest request) {
        return payments.order(accountId, request.getProductId());
    }

    @Operation(summary = "Back from the payment page: is it paid? Can be called again; gems are never given twice")
    @PostMapping("/orders/{orderId}/confirm")
    OrderResult confirm(@CurrentAccount Long accountId, @PathVariable("orderId") Long orderId) {
        return payments.confirm(accountId, orderId);
    }
}
