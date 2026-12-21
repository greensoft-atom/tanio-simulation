package io.tanio.player.wallet.application;

import io.tanio.common.data.Cached;
import io.tanio.player.wallet.domain.VipRuleRepository;
import io.tanio.player.wallet.domain.VipTable;
import java.time.Clock;
import org.springframework.stereotype.Component;

/** Keeps the VIP levels in memory. A change in the database is seen after at most 60 seconds. */
@Component
class VipTableCache {

    private final Cached<VipTable> table;

    VipTableCache(VipRuleRepository rules, Clock clock) {
        table = new Cached<>("vip_rule", clock, () -> new VipTable(rules.findAll()));
    }

    VipTable get() {
        return table.get();
    }
}
