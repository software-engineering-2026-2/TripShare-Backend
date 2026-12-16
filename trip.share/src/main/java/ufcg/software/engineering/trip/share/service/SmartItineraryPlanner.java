package ufcg.software.engineering.trip.share.service;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ufcg.software.engineering.trip.share.models.TimeConstraint;
import ufcg.software.engineering.trip.share.models.TimeConstraintType;
import ufcg.software.engineering.trip.share.service.utils.ItineraryTiming;

public final class SmartItineraryPlanner {
    private static final long NANOS_PER_MINUTE = 60_000_000_000L;
    private static final long NANOS_PER_DAY = 1440 * NANOS_PER_MINUTE;
    private static final double EARTH_RADIUS_KM = 6371.0088;
    private static final Comparator<Candidate> BY_ID = Comparator.comparing(Candidate::id);

    private SmartItineraryPlanner() {}

    public record Candidate(UUID id, short durationMinutes, TimeConstraint constraint,
                            BigDecimal latitude, BigDecimal longitude) {
        private boolean hasCoordinates() {
            return latitude != null && longitude != null;
        }
    }

    public record Scheduled(Candidate candidate, LocalTime startsAt, Short travelMinutes, boolean estimatePending,
                            boolean constraintViolated, boolean outsideWindow) {}

    public record Plan(List<Scheduled> scheduled, List<Candidate> unscheduled) {}

    public static Plan plan(List<Candidate> candidates, LocalTime departure, LocalTime returnTime, double speedKmh) {
        List<Candidate> ordered = candidates.stream().sorted(BY_ID).toList();
        List<Candidate> remaining = new ArrayList<>(ordered);
        List<Slot> slots = new ArrayList<>();
        long dayStart = departure.toNanoOfDay();

        List<Candidate> fixed = ordered.stream()
                .filter(candidate -> candidate.constraint().type() == TimeConstraintType.FIXED_START)
                .sorted(Comparator.comparing(candidate -> candidate.constraint().start()))
                .toList();
        Slot previous = null;
        for (Candidate candidate : fixed) {
            long fixedStart = candidate.constraint().start().toNanoOfDay();
            Slot slot = fitInGap(candidate, previous, null, dayStart, fixedStart, Long.MAX_VALUE, speedKmh);
            if (slot != null && slot.start() == fixedStart) {
                slots.add(slot);
                remaining.remove(candidate);
                previous = slot;
            }
        }

        List<Candidate> windows = ordered.stream()
                .filter(candidate -> candidate.constraint().type() == TimeConstraintType.WINDOW)
                .sorted(Comparator.comparing(candidate -> candidate.constraint().end()))
                .toList();
        for (Candidate candidate : windows) {
            if (insertEarliest(slots, candidate, dayStart, candidate.constraint().start().toNanoOfDay(),
                    candidate.constraint().end().toNanoOfDay(), speedKmh)) {
                remaining.remove(candidate);
            }
        }
        for (Candidate candidate : windows) {
            if (remaining.contains(candidate)
                    && tryReorderingWindow(slots, candidate, dayStart, returnTime.toNanoOfDay(), speedKmh)) {
                remaining.remove(candidate);
            }
        }
        for (Candidate candidate : fixed) {
            if (remaining.contains(candidate) && insertEarliest(slots, candidate, dayStart,
                    candidate.constraint().start().toNanoOfDay(), Long.MAX_VALUE, speedKmh)) {
                remaining.remove(candidate);
            }
        }
        fillGaps(slots, remaining, dayStart, returnTime.toNanoOfDay(), speedKmh);
        fillGaps(slots, remaining, dayStart, Long.MAX_VALUE, speedKmh);

        List<Scheduled> scheduled = new ArrayList<>();
        previous = null;
        for (Slot slot : slots) {
            Candidate candidate = slot.candidate();
            LocalTime start = LocalTime.ofNanoOfDay(slot.start());
            Short travel = previous == null ? null : travelMinutes(previous.candidate(), candidate, speedKmh);
            boolean pending = !candidate.hasCoordinates() || (previous != null && travel == null);
            scheduled.add(new Scheduled(candidate, start, travel, pending,
                    violatesConstraint(slot), ItineraryTiming.outsideWindow(start, candidate.durationMinutes(),
                    departure, returnTime)));
            previous = slot;
        }
        return new Plan(List.copyOf(scheduled), List.copyOf(remaining));
    }

    private static boolean tryReorderingWindow(List<Slot> slots, Candidate candidate, long departure,
                                               long returnTime, double speedKmh) {
        for (int index = 0; index < slots.size(); index++) {
            Candidate displaced = slots.get(index).candidate();
            if (displaced.constraint().type() != TimeConstraintType.WINDOW) {
                continue;
            }
            Slot previous = index == 0 ? null : slots.get(index - 1);
            Slot next = index == slots.size() - 1 ? null : slots.get(index + 1);
            Slot replacement = fitInGap(candidate, previous, next, departure, candidate.constraint().start().toNanoOfDay(),
                    Math.min(returnTime, candidate.constraint().end().toNanoOfDay()), speedKmh);
            if (replacement == null) {
                continue;
            }
            List<Slot> reordered = new ArrayList<>(slots);
            reordered.set(index, replacement);
            if (insertEarliest(reordered, displaced, departure, displaced.constraint().start().toNanoOfDay(),
                    Math.min(returnTime, displaced.constraint().end().toNanoOfDay()), speedKmh)) {
                slots.clear();
                slots.addAll(reordered);
                return true;
            }
        }
        return false;
    }

    private static boolean insertEarliest(List<Slot> slots, Candidate candidate, long departure, long earliestStart,
                                          long latestEnd, double speedKmh) {
        for (int index = 0; index <= slots.size(); index++) {
            Slot previous = index == 0 ? null : slots.get(index - 1);
            Slot next = index == slots.size() ? null : slots.get(index);
            Slot slot = fitInGap(candidate, previous, next, departure, earliestStart, latestEnd, speedKmh);
            if (slot != null) {
                slots.add(index, slot);
                return true;
            }
        }
        return false;
    }

    private static void fillGaps(List<Slot> slots, List<Candidate> remaining, long departure, long latestEnd,
                                 double speedKmh) {
        for (int index = 0; index <= slots.size() && !remaining.isEmpty(); index++) {
            Slot previous = index == 0 ? null : slots.get(index - 1);
            Slot next = index == slots.size() ? null : slots.get(index);
            Candidate reference = previous != null ? previous.candidate() : next == null ? null : next.candidate();
            Comparator<Candidate> preference = byProximityTo(reference);
            Slot best = null;
            for (Candidate candidate : remaining) {
                long earliestStart = candidate.constraint().type() == TimeConstraintType.FIXED_START
                        ? candidate.constraint().start().toNanoOfDay() : departure;
                Slot slot = fitInGap(candidate, previous, next, departure, earliestStart, latestEnd, speedKmh);
                if (slot != null && (best == null || preference.compare(candidate, best.candidate()) < 0)) {
                    best = slot;
                }
            }
            if (best != null) {
                slots.add(index, best);
                remaining.remove(best.candidate());
            }
        }
    }

    private static Slot fitInGap(Candidate candidate, Slot previous, Slot next, long departure, long earliestStart,
                                 long latestEnd, double speedKmh) {
        long available = previous == null ? departure
                : previous.end() + travelNanos(previous.candidate(), candidate, speedKmh);
        long start = Math.max(available, earliestStart);
        Slot slot = new Slot(candidate, start);
        if (start >= NANOS_PER_DAY || slot.end() > latestEnd) {
            return null;
        }
        if (next != null && slot.end() + travelNanos(candidate, next.candidate(), speedKmh) > next.start()) {
            return null;
        }
        return slot;
    }

    private static boolean violatesConstraint(Slot slot) {
        TimeConstraint constraint = slot.candidate().constraint();
        return switch (constraint.type()) {
            case FREE -> false;
            case FIXED_START -> slot.start() != constraint.start().toNanoOfDay();
            case WINDOW -> slot.start() < constraint.start().toNanoOfDay() || slot.end() > constraint.end().toNanoOfDay();
        };
    }

    public static Map<UUID, List<Candidate>> distribute(List<UUID> dayIdsByDate, Map<UUID, Integer> initialCounts,
                                                        List<Candidate> globalCandidates) {
        Map<UUID, List<Candidate>> assigned = new LinkedHashMap<>();
        for (UUID dayId : dayIdsByDate) {
            assigned.put(dayId, new ArrayList<>());
        }
        List<Candidate> ordered = globalCandidates.stream().sorted(BY_ID).toList();
        List<Candidate> located = new ArrayList<>(ordered.stream().filter(Candidate::hasCoordinates).toList());
        // O UUID ancora cada grupo. A meta de tamanho divide os itens localizados pelos dias disponíveis.
        for (int groupsLeft = Math.min(located.size(), dayIdsByDate.size()); groupsLeft > 0; groupsLeft--) {
            int groupSize = (int) Math.ceil((double) located.size() / groupsLeft);
            Candidate anchor = located.remove(0);
            List<Candidate> group = new ArrayList<>();
            group.add(anchor);
            if (groupSize > 1) {
                group.addAll(located.stream().sorted(byProximityTo(anchor)).limit(groupSize - 1).toList());
                located.removeAll(group);
            }
            assignGroup(assigned, initialCounts, group);
        }
        for (Candidate candidate : ordered) {
            if (!candidate.hasCoordinates()) {
                assignGroup(assigned, initialCounts, List.of(candidate));
            }
        }
        assigned.values().removeIf(List::isEmpty);
        assigned.replaceAll((dayId, group) -> List.copyOf(group));
        return Collections.unmodifiableMap(assigned);
    }

    private static void assignGroup(Map<UUID, List<Candidate>> assigned, Map<UUID, Integer> initialCounts,
                                    List<Candidate> group) {
        // A ordem por data no mapa é o desempate para dias com a mesma carga.
        assigned.entrySet().stream()
                .min(Comparator.comparingInt(entry -> initialCounts.getOrDefault(entry.getKey(), 0)
                        + entry.getValue().size()))
                .ifPresent(entry -> entry.getValue().addAll(group));
    }

    private static Comparator<Candidate> byProximityTo(Candidate reference) {
        return Comparator.comparing((Candidate candidate) -> !candidate.hasCoordinates())
                .thenComparingDouble(candidate -> distanceKm(reference, candidate))
                .thenComparing(BY_ID);
    }

    private static long travelNanos(Candidate from, Candidate to, double speedKmh) {
        Short minutes = travelMinutes(from, to, speedKmh);
        return minutes == null ? 0 : minutes * NANOS_PER_MINUTE;
    }

    private static Short travelMinutes(Candidate from, Candidate to, double speedKmh) {
        if (!from.hasCoordinates() || !to.hasCoordinates()) {
            return null;
        }
        // Uma perna desse tamanho jamais permite outro início dentro do mesmo dia.
        return (short) Math.min(Short.MAX_VALUE, Math.ceil(distanceKm(from, to) * 60 / speedKmh));
    }

    private static double distanceKm(Candidate from, Candidate to) {
        if (from == null || !from.hasCoordinates() || !to.hasCoordinates()) {
            return Double.POSITIVE_INFINITY;
        }
        double latitudeFrom = Math.toRadians(from.latitude().doubleValue());
        double latitudeTo = Math.toRadians(to.latitude().doubleValue());
        double halfLatitude = Math.sin((latitudeTo - latitudeFrom) / 2);
        double halfLongitude = Math.sin(Math.toRadians(to.longitude().doubleValue() - from.longitude().doubleValue()) / 2);
        double haversine = halfLatitude * halfLatitude
                + Math.cos(latitudeFrom) * Math.cos(latitudeTo) * halfLongitude * halfLongitude;
        return EARTH_RADIUS_KM * 2 * Math.asin(Math.sqrt(Math.min(1, haversine)));
    }

    private record Slot(Candidate candidate, long start) {
        private long end() {
            return start + candidate.durationMinutes() * NANOS_PER_MINUTE;
        }
    }
}
