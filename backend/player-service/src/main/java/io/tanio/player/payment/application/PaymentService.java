package io.tanio.player.payment.application;

import io.tanio.common.data.Json;
import io.tanio.common.data.Settings;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.payment.domain.OrderStatus;
import io.tanio.player.payment.domain.PaymentEvent;
import io.tanio.player.payment.domain.PaymentEventRepository;
import io.tanio.player.payment.domain.PaymentOrder;
import io.tanio.player.payment.domain.PaymentOrderRepository;
import io.tanio.player.payment.domain.PaymentOutcome;
import io.tanio.player.payment.domain.PaymentProduct;
import io.tanio.player.payment.domain.PaymentProductRepository;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.wallet.application.WalletService;
import java.time.Clock;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gem packs for real money (docs/backend/economy-and-shop.md, section 3). The payment API is asked outside a transaction,
 * and what it says is booked by {@link PaymentRecorder}. Callbacks: {@link PaymentCallbacks}.
 */
@Slf4j
@Service
public class PaymentService {

    private final PaymentProductRepository products;
    private final PaymentOrderRepository orders;
    private final PaymentEventRepository events;
    private final PaymentRecorder recorder;
    private final PaymentGateway gateway;
    private final PaymentSettings config;
    private final ProfileService profiles;
    private final WalletService wallets;
    private final Transactions transactions;
    private final Json json;
    private final Clock clock;
    private final IntSupplier enabled;

    public PaymentService(PaymentProductRepository products, PaymentOrderRepository orders, PaymentEventRepository events,
            PaymentRecorder recorder, PaymentGateway gateway, PaymentSettings config, ProfileService profiles, WalletService wallets,
            Transactions transactions, Json json, Settings settings, Clock clock) {
        this.products = products;
        this.orders = orders;
        this.events = events;
        this.recorder = recorder;
        this.gateway = gateway;
        this.config = config;
        this.profiles = profiles;
        this.wallets = wallets;
        this.transactions = transactions;
        this.json = json;
        this.clock = clock;
        this.enabled = settings.number("payment.enabled");
    }

    // ---------------------------------------------------------------- player

    public ProductList products() {
        return new ProductList(isOpen(),
                products.findByEnabledTrueOrderBySortAscIdAsc().stream().map(ProductInfo::of).collect(Collectors.toList()));
    }

    /** A new order, and the page where the player pays. Nothing is paid here. */
    public OrderStarted order(Long accountId, Long productId) {
        if (!isOpen()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_OFF", "Gems can't be bought at the moment");
        }
        OrderInfo order = transactions.run(() -> {
            profiles.lockActive(accountId); // one order after the other, so the limit below works
            PaymentProduct product = products.findById(productId).filter(PaymentProduct::getEnabled).orElseThrow(
                    () -> new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_PRODUCT_NOT_FOUND", "There's no gem pack with this id"));
            if (orders.countByAccountIdAndStatus(accountId, OrderStatus.CREATED) >= config.getMaxOpenOrders()) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "PAYMENT_TOO_MANY_ORDERS",
                        "Finish or wait for the open orders first. An order is closed after " + config.getOrderLifetime().toMinutes() + " minutes");
            }
            return OrderInfo.of(orders.save(PaymentOrder.create(accountId, product, clock.instant(), config.getOrderLifetime())));
        });
        try {
            return new OrderStarted(order, gateway.start(order));
        } catch (PaymentApiException e) {
            log.warn("Payment API: order {} can't start: {}", order.getId(), e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_UNAVAILABLE", "The payment system doesn't answer. Try again later");
        }
    }

    /**
     * The player is back from the payment page. If the order isn't paid yet, the payment API is asked. Can be called as
     * often as the client wants; it never books twice.
     */
    public OrderResult confirm(Long accountId, Long orderId) {
        PaymentOrder order = orders.findById(orderId).filter(o -> o.getAccountId().equals(accountId)).orElseThrow(PaymentService::orderNotFound);
        if (order.getStatus().canBePaid()) {
            book(ask(OrderInfo.of(order)), PaymentEvent.Source.CONFIRM);
        }
        return new OrderResult(get(orderId), wallets.info(accountId));
    }

    // ---------------------------------------------------------------- job

    /** Asks the payment API about orders that are open for a while, and closes those whose time is over. */
    public String verifyOpenOrders() {
        List<Long> open = orders.idsOf(OrderStatus.CREATED, clock.instant().minus(config.getVerifyAfter()),
                PageRequest.of(0, config.getVerifyBatch()));
        int paid = 0;
        int expired = 0;
        int noAnswer = 0;
        for (Long id : open) {
            PaymentResult result = ask(get(id));
            if (result == null) {
                noAnswer++;
            } else if (book(result, PaymentEvent.Source.JOB) == PaymentOutcome.CREDITED) {
                paid++;
            }
            if (transactions.run(() -> recorder.expire(id))) {
                expired++;
            }
        }
        return open.size() + " open orders: " + paid + " paid, " + expired + " expired, " + noAnswer + " without an answer";
    }

    // ---------------------------------------------------------------- admin

    /** Newest first. Both filters may be null. */
    public PageResponse<OrderInfo> find(Long accountId, OrderStatus status, PageQuery page) {
        return page.answer(orders.find(accountId, status, page.beforeId(), page.rows()), OrderInfo::of, PaymentOrder::getId);
    }

    public OrderDetails details(Long orderId) {
        List<OrderDetails.Message> messages = events.findByOrderIdOrderByIdAsc(orderId).stream()
                .map(e -> new OrderDetails.Message(e.getId(), e.getSource(), e.getOutcome(), json.tree(e.getPayload()), e.getCreatedAt()))
                .collect(Collectors.toList());
        return new OrderDetails(get(orderId), messages);
    }

    /** See {@link PaymentRecorder#accept}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public OrderInfo accept(Long orderId) {
        return recorder.accept(orderId);
    }

    /** See {@link PaymentRecorder#refuse}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public OrderInfo refuse(Long orderId, String reason) {
        return recorder.refuse(orderId, reason);
    }

    // ---------------------------------------------------------------- helpers

    /** New orders are possible: an admin hasn't switched them off, and a payment API is connected. */
    private boolean isOpen() {
        return enabled.getAsInt() == 1 && config.hasGateway();
    }

    /** @return null if the payment API doesn't answer. Then the job asks again later */
    private PaymentResult ask(OrderInfo order) {
        try {
            PaymentResult result = gateway.verify(order);
            String problem = result.problem();
            if (problem != null || !order.getId().equals(result.getOrderId())) {
                throw new PaymentApiException("wrong answer for order " + order.getId() + ": " + (problem == null ? result : problem));
            }
            return result;
        } catch (PaymentApiException e) {
            log.warn("Payment API: no answer for order {}: {}", order.getId(), e.getMessage());
            return null;
        }
    }

    /** @return null if there was nothing to book */
    private PaymentOutcome book(PaymentResult result, PaymentEvent.Source source) {
        if (result == null || result.getStatus() == PaymentResult.Status.PENDING) {
            return null;
        }
        return transactions.run(() -> recorder.record(result, source, json.write(result)));
    }

    private OrderInfo get(Long orderId) {
        return OrderInfo.of(orders.findById(orderId).orElseThrow(PaymentService::orderNotFound));
    }

    static ApiException orderNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "There's no order with this id");
    }
}
