package com.kainazi.one.order;

import com.kainazi.one.web.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;

public final class OrderMoney {

    private static final int SCALE = 2;
    private static final RoundingMode ROUNDING = RoundingMode.HALF_UP;

    private OrderMoney() {
    }

    public static BigDecimal money(BigDecimal value, String field) {
        if (value == null) {
            throw new ApiException(400, field + " is required");
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(400, field + " cannot be negative");
        }
        return value.setScale(SCALE, ROUNDING);
    }

    public static BigDecimal moneyOrZero(BigDecimal value, String field) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(SCALE, ROUNDING);
        }
        return money(value, field);
    }

    public static BigDecimal lineGross(BigDecimal unitPrice, int quantity) {
        return unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(SCALE, ROUNDING);
    }

    public static BigDecimal lineTotal(BigDecimal unitPrice, int quantity, BigDecimal discount, BigDecimal tax) {
        BigDecimal total = lineGross(unitPrice, quantity).subtract(discount).add(tax);
        if (total.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(400, "Line total cannot be negative");
        }
        return total.setScale(SCALE, ROUNDING);
    }

    public static BigDecimal orderTotal(
            BigDecimal subtotal, BigDecimal discountAmount, BigDecimal taxAmount, BigDecimal shippingAmount) {
        BigDecimal total = subtotal.subtract(discountAmount).add(taxAmount).add(shippingAmount);
        if (total.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(400, "Order total cannot be negative");
        }
        return total.setScale(SCALE, ROUNDING);
    }
}
