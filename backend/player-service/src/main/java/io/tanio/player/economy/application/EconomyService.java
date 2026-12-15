package io.tanio.player.economy.application;

import io.tanio.player.economy.domain.Currency;
import io.tanio.player.economy.domain.Loadout;
import io.tanio.player.economy.domain.LoadoutRepository;
import io.tanio.player.economy.domain.Wallet;
import io.tanio.player.economy.domain.WalletRepository;
import java.util.EnumMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EconomyService {

    private final WalletRepository wallets;
    private final LoadoutRepository loadouts;

    /** Part of the transaction that creates a player. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void openAccount(Long accountId) {
        for (Currency currency : Currency.values()) {
            wallets.save(Wallet.empty(accountId, currency));
        }
        loadouts.save(Loadout.standard(accountId));
    }

    public Map<Currency, Long> balances(Long accountId) {
        Map<Currency, Long> result = new EnumMap<>(Currency.class);
        for (Wallet wallet : wallets.findByAccountId(accountId)) {
            result.put(wallet.getCurrency(), wallet.getBalance());
        }
        return result;
    }

    public Loadout loadout(Long accountId) {
        return loadouts.findById(accountId)
                .orElseThrow(() -> new IllegalStateException("No loadout for account " + accountId));
    }
}
