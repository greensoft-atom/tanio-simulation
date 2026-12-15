package io.tanio.player.economy.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletRepository extends JpaRepository<Wallet, Wallet.Key> {

    List<Wallet> findByAccountId(Long accountId);
}
