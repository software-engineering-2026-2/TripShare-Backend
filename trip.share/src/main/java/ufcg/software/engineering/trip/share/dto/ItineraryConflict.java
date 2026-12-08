package ufcg.software.engineering.trip.share.dto;

import java.time.LocalDate;
import java.util.UUID;

public record ItineraryConflict(UUID id, String name, LocalDate startDate, LocalDate endDate) {}
