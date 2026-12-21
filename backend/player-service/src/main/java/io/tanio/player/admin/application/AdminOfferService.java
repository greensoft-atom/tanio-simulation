package io.tanio.player.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.player.shop.application.CatalogInfo;
import io.tanio.player.shop.application.OfferInfo;
import io.tanio.player.shop.application.OfferService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** What an admin can do with the shop. An offer is never deleted, only switched off: old purchases point to it. */
@Service
@RequiredArgsConstructor
public class AdminOfferService {

    private static final String OFFER = "OFFER";

    private final OfferService offers;
    private final AdminAudit audit;
    private final Transactions transactions;

    public CatalogInfo all() {
        return offers.all();
    }

    public OfferInfo create(AdminCall by, OfferInfo wanted) {
        OfferInfo created = transactions.run(() -> {
            OfferInfo offer = offers.create(wanted);
            audit.write(by, "OFFER_CREATE", OFFER, offer.getId(), "new", offer);
            return offer;
        });
        offers.readAgain();
        return created;
    }

    public OfferInfo change(AdminCall by, Long id, OfferInfo wanted) {
        OfferInfo changed = transactions.run(() -> {
            OfferInfo old = offers.get(id);
            OfferInfo offer = offers.change(id, wanted);
            audit.write(by, "OFFER_CHANGE", OFFER, id, "old", old, "new", offer);
            return offer;
        });
        offers.readAgain();
        return changed;
    }
}
