package com.orangia.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Utilitaires de formatage et de conversion de dates.
 */
public final class DateUtils {

    public static final DateTimeFormatter DATE_FORMAT_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    public static final DateTimeFormatter DATETIME_FORMAT_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private DateUtils() {
    }

    public static String formatDate(LocalDate date) {
        return date == null ? "" : date.format(DATE_FORMAT_FR);
    }

    public static String formatDateTime(LocalDateTime dateTime) {
        return dateTime == null ? "" : dateTime.format(DATETIME_FORMAT_FR);
    }

    public static LocalDate parseDate(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim(), DATE_FORMAT_FR);
        } catch (DateTimeParseException e) {
            return LocalDate.parse(text.trim()); // fallback ISO yyyy-MM-dd
        }
    }

    public static boolean isWithinRange(LocalDate target, LocalDate start, LocalDate end) {
        if (target == null) {
            return false;
        }
        boolean afterStart = (start == null) || !target.isBefore(start);
        boolean beforeEnd = (end == null) || !target.isAfter(end);
        return afterStart && beforeEnd;
    }
}