package com.kainazi.one.marketplace.myntra;

/** How a sellable quantity is derived from internal stock balances when no explicit quantity is given. */
public enum InventoryAvailableMode {
    ON_HAND_MINUS_RESERVED,
    ON_HAND;

    public int compute(int onHand, int reserved) {
        int value = this == ON_HAND ? onHand : onHand - reserved;
        return Math.max(0, value);
    }
}
