package io.tanio.player.payment.application;

import java.util.List;
import lombok.Value;

/** The gem packs. If available is false, the client shows "not possible at the moment" instead of the packs. */
@Value
public class ProductList {
    boolean available;
    List<ProductInfo> products;
}
