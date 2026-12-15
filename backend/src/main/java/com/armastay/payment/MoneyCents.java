package com.armastay.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyCents {

    private MoneyCents() {
    }

    public static long fromMajor(BigDecimal amount) {
        if (amount == null) {
            return 0L;
        }
        return amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }
}
