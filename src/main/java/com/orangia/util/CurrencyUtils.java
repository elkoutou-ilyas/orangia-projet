package com.orangia.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Utilitaires de formatage monétaire (MAD).
 */
public final class CurrencyUtils {

    private static final String DEVISE = "MAD";

    private CurrencyUtils() {
    }

    public static String formatMad(BigDecimal montant) {
        BigDecimal value = montant == null ? BigDecimal.ZERO : montant.setScale(2, RoundingMode.HALF_UP);
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.FRANCE);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        DecimalFormat df = new DecimalFormat("#,##0.00", symbols);
        return df.format(value) + " " + DEVISE;
    }

    public static BigDecimal round(BigDecimal montant) {
        return montant == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : montant.setScale(2, RoundingMode.HALF_UP);
    }
}