package ufcg.software.engineering.trip.share.service.utils;

import java.time.LocalTime;

public final class ItineraryTiming {
    private ItineraryTiming() {}

    public static boolean hasMicrosecondPrecision(LocalTime time) {
        return time.getNano() % 1_000 == 0;
    }

    public static boolean outsideWindow(LocalTime start, int duration, LocalTime departure, LocalTime returns) {
        return start.isBefore(departure) || endNanos(start, duration) > returns.toNanoOfDay();
    }

    public static long endNanos(LocalTime start, int duration) {
        return start.toNanoOfDay() + duration * 60_000_000_000L;
    }
}
