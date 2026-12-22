package io.tanio.player.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.common.data.IdempotentRequests;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.admin.application.AdminPaymentService;
import io.tanio.player.payment.application.OrderDetails;
import io.tanio.player.payment.application.OrderInfo;
import io.tanio.player.payment.domain.OrderStatus;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** docs/backend/administration.md, section 4.3, "payments". */
@Tag(name = "admin: payments")
@RestController
@RequestMapping("/api/v1/admin/player/payments/orders")
@RequiredArgsConstructor
public class AdminPaymentController {

    private final AdminPaymentService payments;
    private final IdempotentRequests requests;

    @Operation(summary = "Orders, newest first. For example all in REVIEW, or all of one player")
    @GetMapping
    PageResponse<OrderInfo> orders(@RequestParam(name = "accountId", required = false) Long accountId,
            @RequestParam(name = "status", required = false) OrderStatus status, PageQuery page) {
        return payments.orders(accountId, status, page);
    }

    @Operation(summary = "One order and every message of the payment API about it, as it arrived")
    @GetMapping("/{id}")
    OrderDetails order(@PathVariable("id") Long id) {
        return payments.order(id);
    }

    @Operation(summary = "Give the gems of an order in REVIEW, although another amount was paid. Needs an Idempotency-Key")
    @PostMapping("/{id}/accept")
    OrderDetails accept(@CurrentAccount Long adminId, @PathVariable("id") Long id, @RequestHeader(IdempotentRequests.HEADER) String key,
            @Valid @RequestBody ReasonRequest request, HttpServletRequest http) {
        return requests.once(adminId, key, "POST /admin/player/payments/orders/" + id + "/accept", request, OrderDetails.class,
                () -> payments.accept(AdminCall.of(adminId, http, request), id));
    }

    @Operation(summary = "Close an order in REVIEW without gems. Then give the money back in the payment system")
    @PostMapping("/{id}/refuse")
    OrderDetails refuse(@CurrentAccount Long adminId, @PathVariable("id") Long id, @Valid @RequestBody ReasonRequest request,
            HttpServletRequest http) {
        return payments.refuse(AdminCall.of(adminId, http, request), id);
    }
}
