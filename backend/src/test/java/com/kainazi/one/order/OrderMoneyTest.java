package com.kainazi.one.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.kainazi.one.web.ApiException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class OrderMoneyTest {

    @Test
    void calculatesLineAndOrderTotals() {
        BigDecimal line = OrderMoney.lineTotal(new BigDecimal("10.00"), 3, new BigDecimal("1.00"), new BigDecimal("0.50"));
        assertEquals(new BigDecimal("29.50"), line);
        BigDecimal total = OrderMoney.orderTotal(
                new BigDecimal("30.00"), new BigDecimal("2.00"), new BigDecimal("1.00"), new BigDecimal("5.00"));
        assertEquals(new BigDecimal("34.00"), total);
    }

    @Test
    void rejectsNegativeAmounts() {
        ApiException ex = assertThrows(ApiException.class, () -> OrderMoney.money(new BigDecimal("-1"), "Unit price"));
        assertEquals(400, ex.getStatus());
    }
}
