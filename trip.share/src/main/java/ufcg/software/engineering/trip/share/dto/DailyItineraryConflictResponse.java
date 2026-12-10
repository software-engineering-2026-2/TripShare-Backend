package ufcg.software.engineering.trip.share.dto;

import java.util.List;
import ufcg.software.engineering.trip.share.dto.DailyItineraryResponse.Warning;

public record DailyItineraryConflictResponse(int status, String message, long revision,
                                             String confirmation, List<Warning> warnings) {}
