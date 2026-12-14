package com.kainazi.one.architecture.fixtures;

import com.kainazi.one.order.SalesOrderRepository;

/** Test-only example of the repository bypass ArchUnit must reject. */
public class IllegalOrderRepositoryBypass {

    @SuppressWarnings("unused")
    private final SalesOrderRepository orders;

    public IllegalOrderRepositoryBypass(SalesOrderRepository orders) {
        this.orders = orders;
    }
}
