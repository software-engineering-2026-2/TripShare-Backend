package ufcg.software.engineering.trip.share.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import ufcg.software.engineering.trip.share.models.Activity;
import ufcg.software.engineering.trip.share.models.ItineraryDay;
import ufcg.software.engineering.trip.share.models.TimeConstraintType;

public final class DailyItineraryResponse {
    private DailyItineraryResponse() {}

    public record Days(long revision, List<DaySummary> days) {}

    public record Detail(long revision, Day day) {}

    public record Saved(long revision, List<Day> days) {}

    public record DaySummary(UUID id, LocalDate date, LocalTime departureTime, LocalTime returnTime,
                             long activityCount) {
        public static DaySummary from(ItineraryDay day, long activityCount) {
            return new DaySummary(day.getId(), day.getDay(), day.getDepartureTime(), day.getReturnTime(),
                    activityCount);
        }
    }

    public record Day(UUID id, LocalDate date, LocalTime departureTime, LocalTime returnTime,
                      List<Entry> activities, List<Warning> warnings) {
        public static Day from(ItineraryDay day, List<Entry> activities, List<Warning> warnings) {
            return new Day(day.getId(), day.getDay(), day.getDepartureTime(), day.getReturnTime(),
                    activities, warnings);
        }
    }

    public record Entry(UUID id, UUID placeId, String name, String description, BigDecimal latitude,
                        BigDecimal longitude, LocalTime startsAt, LocalDateTime endsAt, short durationMinutes,
                        int position, boolean locationPending, Short travelMinutes, boolean estimatePending,
                        TimeConstraintType timeConstraint, LocalTime constraintStart, LocalTime constraintEnd) {
        public static Entry from(ItineraryDay day, Activity activity) {
            var place = activity.getPlace();
            var latitude = activity.getLatitude();
            var longitude = activity.getLongitude();
            if (latitude == null && place != null) {
                latitude = place.getLatitude();
                longitude = place.getLongitude();
            }
            var constraint = activity.getTimeConstraint();
            return new Entry(activity.getId(), place == null ? null : place.getId(), activity.getName(),
                    activity.getDescription(), latitude, longitude, activity.getStartsAt(),
                    day.getDay().atTime(activity.getStartsAt()).plusMinutes(activity.getDurationMinutes()),
                    activity.getDurationMinutes(), activity.getPosition(), latitude == null || longitude == null,
                    activity.getTravelMinutes(), activity.isEstimatePending(), constraint.type(),
                    constraint.start(), constraint.end());
        }
    }

    public enum WarningCode {
        OUTSIDE_DAY_WINDOW,
        OVERLAP,
        CONSTRAINT_VIOLATED,
        ESTIMATE_PENDING
    }

    public record Warning(WarningCode code, UUID dayId, List<Integer> positions) {}
}
