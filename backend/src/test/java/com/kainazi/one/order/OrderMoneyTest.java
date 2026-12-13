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
        // Order total bases on Σ line totals (incl. line discount/tax), then order-level adjustments (F-06).
        BigDecimal total = OrderMoney.orderTotal(
                line, new BigDecimal("2.00"), new BigDecimal("1.00"), new BigDecimal("5.00"));
        assertEquals(new BigDecimal("33.50"), total);
    }

    @Test
    void rejectsNegativeAmounts() {
        ApiException ex = assertThrows(ApiException.class, () -> OrderMoney.money(new BigDecimal("-1"), "Unit price"));
        assertEquals(400, ex.getStatus());
    }

    @Test
    void orderTotalReflectsLineDiscountAndTax() {
        // 2 × 100 - 10 + 5 = 195; plus order shipping 20 → 215 (F-06)
        BigDecimal line = OrderMoney.lineTotal(new BigDecimal("100.00"), 2, new BigDecimal("10.00"), new BigDecimal("5.00"));
        assertEquals(new BigDecimal("195.00"), line);
        assertEquals(
                new BigDecimal("215.00"),
                OrderMoney.orderTotal(line, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("20.00")));
    }
}
