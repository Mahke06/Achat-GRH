package com.achat.backend.common;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public final class HrTime {
    public static final ZoneId HR_ZONE = ZoneId.of("Indian/Antananarivo");

    private HrTime() { }

    public static LocalDate today() { return LocalDate.now(HR_ZONE); }
    public static OffsetDateTime now() { return OffsetDateTime.now(HR_ZONE); }
    public static LocalDateTime localNow() { return LocalDateTime.now(HR_ZONE); }
}
