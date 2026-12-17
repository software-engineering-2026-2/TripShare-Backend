package ufcg.software.engineering.trip.share.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static ufcg.software.engineering.trip.share.dto.DailyItineraryResponse.WarningCode.OUTSIDE_DAY_WINDOW;
import static ufcg.software.engineering.trip.share.dto.DailyItineraryResponse.WarningCode.OVERLAP;
import static ufcg.software.engineering.trip.share.exceptions.DailyItineraryException.Reason.INVALID_REQUEST;
import static ufcg.software.engineering.trip.share.exceptions.DailyItineraryException.Reason.WARNINGS;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;
import ufcg.software.engineering.trip.share.dto.DailyItineraryResponse;
import ufcg.software.engineering.trip.share.dto.DailyItineraryResponse.Warning;
import ufcg.software.engineering.trip.share.dto.SaveDailyItineraryRequest;
import ufcg.software.engineering.trip.share.dto.SaveDailyItineraryRequest.Entry;
import ufcg.software.engineering.trip.share.exceptions.DailyItineraryException;
import ufcg.software.engineering.trip.share.models.Activity;
import ufcg.software.engineering.trip.share.models.ItineraryDay;
import ufcg.software.engineering.trip.share.models.Place;
import ufcg.software.engineering.trip.share.models.TimeConstraint;
import ufcg.software.engineering.trip.share.models.Trip;
import ufcg.software.engineering.trip.share.models.User;
import ufcg.software.engineering.trip.share.repository.ActivityRepository;
import ufcg.software.engineering.trip.share.repository.CartItemRepository;
import ufcg.software.engineering.trip.share.repository.ItineraryDayRepository;
import ufcg.software.engineering.trip.share.repository.PlaceRepository;

@ExtendWith(MockitoExtension.class)
class DailyItineraryServiceTest {
    private static final LocalDate DATE = LocalDate.of(2032, 2, 29);
    private static final UUID TRIP_ID = new UUID(0, 1);
    private static final UUID DAY_ID = new UUID(0, 2);
    private static final AuthenticatedUser OWNER = new AuthenticatedUser("owner", "owner@example.invalid");

    @Mock TripService trips;
    @Mock ItineraryDayRepository days;
    @Mock ActivityRepository activities;
    @Mock CartItemRepository cart;
    @Mock PlaceRepository places;
    @Mock User owner;

    private DailyItineraryService service;
    private Trip trip;
    private ItineraryDay day;

    @BeforeEach
    void setUp() {
        service = new DailyItineraryService(trips, days, activities, cart, places, JsonMapper.builder().build());
        trip = Trip.create(owner, "Viagem", null, DATE, DATE);
        day = ItineraryDay.create(trip, DATE);
        ReflectionTestUtils.setField(day, "id", DAY_ID);
        when(days.findByTripIdAndId(TRIP_ID, DAY_ID)).thenReturn(Optional.of(day));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(shorts = {-1, 0, 1441})
    void save_withInvalidManualDuration_shouldRejectBeforeWriting(Short duration) {
        when(trips.ownedTripForUpdate(TRIP_ID, OWNER)).thenReturn(trip);

        assertThatExceptionOfType(DailyItineraryException.class)
                .isThrownBy(() -> service.save(TRIP_ID, request(List.of(entry("08:00", duration, 0)), null), OWNER))
                .satisfies(error -> assertThat(error.reason()).isEqualTo(INVALID_REQUEST));

        verifyNoInteractions(cart, places);
        assertThat(trip.getItineraryRevision()).isZero();
    }

    @Test
    void save_withTouchingVisitsAtDailyBoundaries_shouldSaveWithoutWarnings() {
        when(trips.ownedTripForUpdate(TRIP_ID, OWNER)).thenReturn(trip);
        when(activities.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var entries = List.of(entry("19:59", (short) 1, 0), entry("08:00", (short) 719, 1));

        var saved = service.save(TRIP_ID, request(entries, null), OWNER);

        assertThat(saved.revision()).isEqualTo(1);
        assertThat(saved.days().get(0).warnings()).isEmpty();
        assertThat(saved.days().get(0).activities()).extracting(DailyItineraryResponse.Entry::position)
                .containsExactly(1, 0);
    }

    @Test
    void save_withOverlapAndWindowViolation_shouldRequireConfirmationForTheSameEntries() {
        when(trips.ownedTripForUpdate(TRIP_ID, OWNER)).thenReturn(trip);
        var first = entry("07:59:59.999999", (short) 1, 0);
        var entries = List.of(first, entry("08:00", (short) 1, 1));

        var warning = assertThrows(DailyItineraryException.class,
                () -> service.save(TRIP_ID, request(entries, null), OWNER));
        assertThat(warning.reason()).isEqualTo(WARNINGS);
        assertThat(warning.warnings()).containsExactly(
                new Warning(OUTSIDE_DAY_WINDOW, DAY_ID, List.of(0)),
                new Warning(OVERLAP, DAY_ID, List.of(0, 1)));
        assertThat(warning.confirmation()).isNotBlank();

        var edited = List.of(first, entry("08:00", (short) 2, 1));
        assertThatExceptionOfType(DailyItineraryException.class)
                .isThrownBy(() -> service.save(TRIP_ID, request(edited, warning.confirmation()), OWNER))
                .satisfies(error -> assertThat(error.reason()).isEqualTo(WARNINGS));
        verifyNoInteractions(cart, places);
        assertThat(trip.getItineraryRevision()).isZero();

        when(activities.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var saved = service.save(TRIP_ID, request(entries, warning.confirmation()), OWNER);
        assertThat(saved.revision()).isEqualTo(1);
        assertThat(saved.days().get(0).warnings()).containsExactlyElementsOf(warning.warnings());
    }

    @Test
    void detail_withNoActivities_shouldReturnEmptyDayAndDefaultWindow() {
        when(trips.ownedTrip(TRIP_ID, OWNER)).thenReturn(trip);

        var response = service.detail(TRIP_ID, DAY_ID, OWNER).day();

        assertThat(response.departureTime()).isEqualTo(LocalTime.of(8, 0));
        assertThat(response.returnTime()).isEqualTo(LocalTime.of(20, 0));
        assertThat(response.activities()).isEmpty();
        assertThat(response.warnings()).isEmpty();
    }

    @Test
    void detail_withLateVisitAndTiedStarts_shouldSortByPositionThenIdAndUseNextDateForEnd() {
        when(trips.ownedTrip(TRIP_ID, OWNER)).thenReturn(trip);
        var first = activity(1, "08:00", 1, null, null, null);
        var second = activity(2, "08:00", 1, null, null, null);
        var third = activity(3, "08:00", 2, null, null, null);
        var late = activity(4, "23:59:59.999999", 0, null, null, null);
        when(activities.findByItineraryDayIdIn(List.of(DAY_ID))).thenReturn(List.of(late, third, second, first));

        var response = service.detail(TRIP_ID, DAY_ID, OWNER).day();

        assertThat(response.activities()).extracting(DailyItineraryResponse.Entry::id)
                .containsExactly(first.getId(), second.getId(), third.getId(), late.getId());
        assertThat(response.activities().get(3).endsAt())
                .isEqualTo(DATE.plusDays(1).atTime(0, 0, 59, 999_999_000));
        assertThat(response.warnings()).contains(new Warning(OUTSIDE_DAY_WINDOW, DAY_ID, List.of(0)));
    }

    @ParameterizedTest
    @CsvSource({
            "0, 0, 10, 20, 0, 0, false",
            ", , 10, 20, 10, 20, false",
            ", , , , , , true"
    })
    void detail_withDifferentCoordinateSources_shouldResolveLocation(
            BigDecimal ownLat, BigDecimal ownLon, BigDecimal catalogLat, BigDecimal catalogLon,
            BigDecimal expectedLat, BigDecimal expectedLon, boolean pending) {
        when(trips.ownedTrip(TRIP_ID, OWNER)).thenReturn(trip);
        Place place = mock(Place.class);
        if (ownLat == null) {
            when(place.getLatitude()).thenReturn(catalogLat);
            when(place.getLongitude()).thenReturn(catalogLon);
        }
        when(activities.findByItineraryDayIdIn(List.of(DAY_ID)))
                .thenReturn(List.of(activity(1, "08:00", 0, place, ownLat, ownLon)));

        var result = service.detail(TRIP_ID, DAY_ID, OWNER).day().activities().get(0);

        assertThat(result.latitude()).isEqualTo(expectedLat);
        assertThat(result.longitude()).isEqualTo(expectedLon);
        assertThat(result.locationPending()).isEqualTo(pending);
    }

    private static SaveDailyItineraryRequest request(List<Entry> entries, String confirmation) {
        var day = new SaveDailyItineraryRequest.Day(DAY_ID, LocalTime.of(8, 0), LocalTime.of(20, 0), entries);
        return new SaveDailyItineraryRequest(0L, List.of(day), null, confirmation);
    }

    private static Entry entry(String start, Short duration, int position) {
        return new Entry(null, null, null, "Visita", null, null, null, LocalTime.parse(start), duration, position);
    }

    private Activity activity(int id, String start, int position, Place place, BigDecimal lat, BigDecimal lon) {
        var details = new Activity.Details(place, "Visita", null, lat, lon, (short) 1, null, false,
                TimeConstraint.free());
        var activity = Activity.create(day, LocalTime.parse(start), position, details);
        ReflectionTestUtils.setField(activity, "id", new UUID(0, id));
        return activity;
    }
}
