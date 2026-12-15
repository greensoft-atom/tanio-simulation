package io.tanio.player.economy.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.io.Serializable;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** The gems of one player in one currency. */
@Entity
@Table(name = "wallet")
@IdClass(Wallet.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Wallet extends AssignedIdEntity<Wallet.Key> {

    @Id
    private Long accountId;
    @Id
    @Enumerated(EnumType.STRING)
    private Currency currency;
    private Long balance;

    public static Wallet empty(Long accountId, Currency currency) {
        Wallet wallet = new Wallet();
        wallet.accountId = accountId;
        wallet.currency = currency;
        wallet.balance = 0L;
        return wallet;
    }

    @Override
    public Key getId() {
        return new Key(accountId, currency);
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private Long accountId;
        private Currency currency;
    }
}
