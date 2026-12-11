package ufcg.software.engineering.trip.share.service.utils;

import java.util.Map;
import java.util.Set;

public final class FoursquareCategoryMapping {
    // Search results return granular categories, so interests also include known descendant IDs.
    private static final Map<String, Set<String>> CATEGORIES_BY_INTEREST = Map.of(
            "BEACHES", Set.of(
                    "4bf58dd8d48988d1e2941735", "52e81612bcbc57f1066b7a30", "4bf58dd8d48988d1e3941735"),
            "TRAILS", Set.of("4bf58dd8d48988d159941735"),
            "RESTAURANTS", Set.of(
                    "4d4b7105d754a06374d81259", "4bf58dd8d48988d16b941735", "4def73e84765ae376e57713a",
                    "4bf58dd8d48988d110941735", "4bf58dd8d48988d111941735", "4bf58dd8d48988d10c941735",
                    "4bf58dd8d48988d145941735", "4bf58dd8d48988d10f941735", "4bf58dd8d48988d113941735",
                    "4bf58dd8d48988d14e941735", "4bf58dd8d48988d1c1941735", "4bf58dd8d48988d1ce941735",
                    "4bf58dd8d48988d1ca941735", "4bf58dd8d48988d1d3941735"),
            "CAFES", Set.of(
                    "63be6904847c3692a84b9bb6", "4bf58dd8d48988d16d941735", "4bf58dd8d48988d1e0931735",
                    "4bf58dd8d48988d1dc931735"),
            "MUSEUMS", Set.of(
                    "4bf58dd8d48988d181941735", "4bf58dd8d48988d18f941735", "4bf58dd8d48988d190941735",
                    "4bf58dd8d48988d191941735", "4bf58dd8d48988d192941735"),
            "LANDMARKS", Set.of(
                    "4bf58dd8d48988d12d941735", "4deefb944765f83613cdba6e", "4bf58dd8d48988d165941735",
                    "50aaa49e4b90af0d42d5de11"),
            "WINERIES", Set.of("4bf58dd8d48988d14b941735", "4bf58dd8d48988d1de941735"));

    private FoursquareCategoryMapping() {}

    public static Set<String> categoryIdsForInterest(String interestCode) {
        return CATEGORIES_BY_INTEREST.getOrDefault(interestCode, Set.of());
    }
}
