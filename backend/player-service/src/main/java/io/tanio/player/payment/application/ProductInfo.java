package io.tanio.player.payment.application;

import io.tanio.player.payment.domain.PaymentProduct;
import io.tanio.player.wallet.domain.Currency;
import lombok.Value;

/** A gem pack, read-only. */
@Value
public class ProductInfo {
    Long id;
    String code;
    long gems;
    Currency currency;
    /** 199 = 1.99 USD. */
    long amountMinor;
    String realCurrency;

    static ProductInfo of(PaymentProduct p) {
        return new ProductInfo(p.getId(), p.getCode(), p.getGems(), p.getCurrency(), p.getAmountMinor(), p.getRealCurrency());
    }
}
