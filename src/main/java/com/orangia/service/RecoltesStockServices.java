package com.orangia.service;

import java.util.Objects;

/** Services and connection-backed DAOs for the accounting harvest/stock view. */
public record RecoltesStockServices(RecolteService recoltes, StockService stock) {
    public RecoltesStockServices {
        Objects.requireNonNull(recoltes, "recoltes obligatoire");
        Objects.requireNonNull(stock, "stock obligatoire");
    }
}
