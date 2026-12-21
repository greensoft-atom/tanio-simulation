package io.tanio.player.wallet.application;

import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.Wallet;
import io.tanio.player.wallet.domain.WalletRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WalletService {

    private final WalletRepository wallets;

    /** Two empty wallets, blue and red. Part of the transaction that creates a player. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void open(Long accountId) {
        for (Currency currency : Currency.values()) {
            wallets.save(Wallet.empty(accountId, currency));
        }
    }

    public WalletInfo info(Long accountId) {
        List<Wallet> both = wallets.findByAccountId(accountId);
        return new WalletInfo(balance(both, Currency.BLUE), balance(both, Currency.RED));
    }

    private static long balance(List<Wallet> wallets, Currency currency) {
        return wallets.stream()
                .filter(w -> w.getCurrency() == currency)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("A player has no " + currency + " wallet"))
                .getBalance();
    }
}
