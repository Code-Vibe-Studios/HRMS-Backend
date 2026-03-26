package com.hrms.modules.leave.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class LeaveDecimalUtils {

    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private LeaveDecimalUtils() {
    }

    public static BigDecimal decimal(int value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal decimal(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal scale(BigDecimal value) {
        if (value == null) {
            return ZERO;
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    public static boolean isZero(BigDecimal value) {
        return scale(value).compareTo(ZERO) == 0;
    }

    public static BigDecimal maxZero(BigDecimal value) {
        return scale(value).max(ZERO);
    }

    public static String format(BigDecimal value) {
        return scale(value).stripTrailingZeros().toPlainString();
    }
}
