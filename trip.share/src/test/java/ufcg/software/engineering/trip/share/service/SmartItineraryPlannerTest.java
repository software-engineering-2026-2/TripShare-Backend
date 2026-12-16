package ufcg.software.engineering.trip.share.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ufcg.software.engineering.trip.share.models.TimeConstraint;
import ufcg.software.engineering.trip.share.models.TimeConstraintType;
import ufcg.software.engineering.trip.share.service.SmartItineraryPlanner.Candidate;
import ufcg.software.engineering.trip.share.service.SmartItineraryPlanner.Plan;
import ufcg.software.engineering.trip.share.service.SmartItineraryPlanner.Scheduled;

class SmartItineraryPlannerTest {
    @Test
    void plan_withFlexibleVisits_shouldSelectNearestAndRoundTravelUp() {
        Candidate far = free(1, 20, "0.030");
        Candidate start = visit(2, 20, fixed("08:00"), "0");
        Candidate near = free(3, 20, "0.005");

        Plan plan = plan(List.of(far, start, near));

        assertThat(plan.scheduled()).containsExactly(
                scheduled(start, "08:00", null, false, false, false),
                scheduled(near, "08:21", (short) 1, false, false, false),
                scheduled(far, "08:44", (short) 3, false, false, false));
        assertThat(plan.unscheduled()).isEmpty();
        assertThat(plan(List.of(near, far, start))).isEqualTo(plan);
    }

    @Test
    void plan_betweenFixedVisits_shouldFitBothTravelLegs() {
        Candidate first = visit(1, 30, fixed("08:00"), "0");
        Candidate second = visit(2, 30, fixed("09:00"), "0");
        Candidate far = free(3, 15, "0.100");
        Candidate near = free(4, 10, "0");

        Plan plan = plan(List.of(far, second, first, near));

        assertThat(plan.scheduled()).containsExactly(
                scheduled(first, "08:00", null, false, false, false),
                scheduled(near, "08:30", (short) 0, false, false, false),
                scheduled(second, "09:00", (short) 0, false, false, false),
                scheduled(far, "09:42", (short) 12, false, false, false));
    }

    @Test
    void plan_withAFeasibleWindow_shouldReserveItBeforeFlexibleVisits() {
        Candidate first = visit(1, 60, fixed("08:00"), "0");
        Candidate second = visit(2, 30, fixed("11:00"), "0");
        Candidate flexible = free(3, 50, "0");
        Candidate restricted = visit(4, 30, window("09:30", "10:00"), "0");

        Plan plan = plan(List.of(flexible, restricted, first, second));

        assertThat(plan.scheduled()).containsExactly(
                scheduled(first, "08:00", null, false, false, false),
                scheduled(restricted, "09:30", (short) 0, false, false, false),
                scheduled(flexible, "10:00", (short) 0, false, false, false),
                scheduled(second, "11:00", (short) 0, false, false, false));
    }

    @Test
    void plan_withTwoWindowsAroundFixedVisit_shouldUseBothFeasibleWindows() {
        Candidate anchor = visit(1, 60, fixed("09:00"), "0");
        Candidate shortVisit = visit(2, 30, window("08:00", "10:30"), "0");
        Candidate longVisit = visit(3, 60, window("08:00", "10:45"), "0");

        Plan plan = plan(List.of(shortVisit, anchor, longVisit));

        assertThat(plan.scheduled()).containsExactly(
                scheduled(longVisit, "08:00", null, false, false, false),
                scheduled(anchor, "09:00", (short) 0, false, false, false),
                scheduled(shortVisit, "10:00", (short) 0, false, false, false));
        assertThat(plan.unscheduled()).isEmpty();
    }

    @Test
    void plan_whenReorderingWouldLeaveNoTravelTime_shouldKeepExistingSlotsAndWarn() {
        Candidate anchor = visit(1, 60, fixed("09:00"), "0");
        Candidate shortVisit = visit(2, 30, window("08:00", "10:30"), "0");
        Candidate longVisit = visit(3, 60, window("08:00", "10:45"), "0.005");

        Plan plan = plan(List.of(shortVisit, anchor, longVisit));

        assertThat(plan.scheduled()).containsExactly(
                scheduled(shortVisit, "08:00", null, false, false, false),
                scheduled(anchor, "09:00", (short) 0, false, false, false),
                scheduled(longVisit, "10:01", (short) 1, false, true, false));
        assertThat(plan.unscheduled()).isEmpty();
    }

    @Test
    void plan_withConflictingRestrictions_shouldKeepVisitsWithViolationAlerts() {
        Candidate fixed = visit(1, 60, fixed("09:00"), "0");
        Candidate displaced = visit(2, 15, fixed("09:00"), "0");
        Candidate window = visit(3, 30, window("09:00", "09:30"), "0");

        Plan plan = plan(List.of(displaced, fixed, window));

        assertThat(plan.scheduled()).containsExactly(
                scheduled(window, "08:00", null, false, true, false),
                scheduled(fixed, "09:00", (short) 0, false, false, false),
                scheduled(displaced, "10:00", (short) 0, false, true, false));
        assertThat(plan.unscheduled()).isEmpty();
    }

    @Test
    void plan_withUnknownCoordinates_shouldPreferLocatedVisitsAndMarkMissingLegs() {
        Candidate unknown = free(1, 20, null);
        Candidate first = visit(2, 15, fixed("08:00"), null);
        Candidate located = free(3, 15, "0");

        Plan plan = plan(List.of(unknown, first, located));

        assertThat(plan.scheduled()).containsExactly(
                scheduled(first, "08:00", null, true, false, false),
                scheduled(located, "08:15", null, true, false, false),
                scheduled(unknown, "08:30", null, true, false, false));
    }

    @Test
    void plan_withLateVisits_shouldWarnAfterReturnAndKeepNextDayStartsUnscheduled() {
        Candidate first = free(1, 10, "0");
        Candidate outside = free(2, 10, "0");
        Candidate unscheduled = free(3, 10, "0");

        Plan plan = SmartItineraryPlanner.plan(List.of(outside, unscheduled, first), time("23:40"),
                time("23:50"), 60);

        assertThat(plan.scheduled()).containsExactly(
                scheduled(first, "23:40", null, false, false, false),
                scheduled(outside, "23:50", (short) 0, false, false, true));
        assertThat(plan.unscheduled()).containsExactly(unscheduled);
    }

    @Test
    void plan_withAnOverflowingFlexibleVisit_shouldPlaceAVisitThatFitsBeforeReturnFirst() {
        Candidate longVisit = free(1, 120, "0");
        Candidate shortVisit = free(2, 30, "0");

        Plan plan = SmartItineraryPlanner.plan(List.of(longVisit, shortVisit), time("08:00"), time("09:00"), 60);

        assertThat(plan.scheduled()).containsExactly(
                scheduled(shortVisit, "08:00", null, false, false, false),
                scheduled(longVisit, "08:30", (short) 0, false, false, true));
    }

    @Test
    void plan_withVerySlowSpeed_shouldKeepAnUnreachableVisitUnscheduled() {
        Candidate first = free(1, 15, "0");
        Candidate distant = free(2, 15, "180");

        Plan plan = SmartItineraryPlanner.plan(List.of(distant, first), time("08:00"), time("20:00"), 0.000001);

        assertThat(plan.scheduled()).containsExactly(scheduled(first, "08:00", null, false, false, false));
        assertThat(plan.unscheduled()).containsExactly(distant);
    }

    @Test
    void distribute_withGlobalCandidates_shouldGroupByProximityAndUpdateDayLoads() {
        UUID firstDay = id(100);
        UUID secondDay = id(101);
        UUID thirdDay = id(102);
        List<UUID> days = List.of(firstDay, secondDay, thirdDay);
        Map<UUID, Integer> initial = Map.of(firstDay, 1);
        Candidate firstGroup = free(1, 20, "0");
        Candidate secondGroup = free(2, 20, "10");
        Candidate secondNeighbor = free(3, 20, "10.001");
        Candidate firstNeighbor = free(4, 20, "0.001");
        Candidate lastGroup = free(5, 20, "20");
        Candidate unknown = free(6, 20, null);

        Map<UUID, List<Candidate>> assigned = SmartItineraryPlanner.distribute(days, initial,
                List.of(secondNeighbor, unknown, lastGroup, firstGroup, firstNeighbor, secondGroup));

        assertThat(assigned.keySet()).containsExactly(firstDay, secondDay, thirdDay);
        assertThat(assigned.get(firstDay)).containsExactly(lastGroup, unknown);
        assertThat(assigned.get(secondDay)).containsExactly(firstGroup, firstNeighbor);
        assertThat(assigned.get(thirdDay)).containsExactly(secondGroup, secondNeighbor);
        assertThat(SmartItineraryPlanner.distribute(days, initial,
                List.of(firstGroup, secondGroup, secondNeighbor, firstNeighbor, lastGroup, unknown))).isEqualTo(assigned);
    }

    private static Plan plan(List<Candidate> candidates) {
        return SmartItineraryPlanner.plan(candidates, time("08:00"), time("20:00"), 60);
    }

    private static Candidate free(int id, int duration, String longitude) {
        return visit(id, duration, TimeConstraint.free(), longitude);
    }

    private static Candidate visit(int id, int duration, TimeConstraint constraint, String longitude) {
        return new Candidate(id(id), (short) duration, constraint, longitude == null ? null : BigDecimal.ZERO,
                longitude == null ? null : new BigDecimal(longitude));
    }

    private static TimeConstraint fixed(String start) {
        return new TimeConstraint(TimeConstraintType.FIXED_START, time(start), null);
    }

    private static TimeConstraint window(String start, String end) {
        return new TimeConstraint(TimeConstraintType.WINDOW, time(start), time(end));
    }

    private static Scheduled scheduled(Candidate candidate, String start, Short travel, boolean pending,
                                       boolean violation, boolean outside) {
        return new Scheduled(candidate, time(start), travel, pending, violation, outside);
    }

    private static UUID id(int number) {
        return new UUID(0, number);
    }

    private static LocalTime time(String value) {
        return LocalTime.parse(value);
    }
}
