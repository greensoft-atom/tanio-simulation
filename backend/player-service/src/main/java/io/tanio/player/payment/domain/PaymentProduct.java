package io.tanio.player.payment.domain;

import io.tanio.player.wallet.domain.Currency;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A gem pack for real money. Changed with an SQL file; the code only reads it. */
@Entity
@Table(name = "payment_product")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PACKAGE) // for the tests of this package
public class PaymentProduct {

    @Id
    private Long id;
    private String code;
    private Long gems;
    @Enumerated(EnumType.STRING)
    private Currency currency;
    /** In the smallest unit of the money: 199 = 1.99 USD. So there are no rounding errors. */
    private Long amountMinor;
    /** USD. */
    private String realCurrency;
    private Integer sort;
    private Boolean enabled;
}
