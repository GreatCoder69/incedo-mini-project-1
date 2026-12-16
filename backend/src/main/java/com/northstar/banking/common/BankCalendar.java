package com.northstar.banking.common;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public final class BankCalendar {
    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private BankCalendar() {}

    public static OffsetDateTime boundary(LocalDate date) {
        return date == null ? null : date.atStartOfDay(ZONE).toOffsetDateTime();
    }

    public static boolean invalidDate(LocalDate date) { return date.getYear() < 1 || date.getYear() > 9999; }
}
