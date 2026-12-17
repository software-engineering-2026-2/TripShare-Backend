package ufcg.software.engineering.trip.share.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ufcg.software.engineering.trip.share.dto.ItineraryConflict;
import ufcg.software.engineering.trip.share.dto.UpdateTripRequest;
import ufcg.software.engineering.trip.share.exceptions.PlannedDatesConflictException;
import ufcg.software.engineering.trip.share.exceptions.TripException;
import ufcg.software.engineering.trip.share.exceptions.TripPeriodConflictException;
import ufcg.software.engineering.trip.share.models.Trip;
import ufcg.software.engineering.trip.share.models.User;
import ufcg.software.engineering.trip.share.repository.*;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.TripService;

@ExtendWith(MockitoExtension.class)
class TripServiceTest {
    private static final LocalDate START = LocalDate.of(2030, 1, 10);
    private static final LocalDate END = LocalDate.of(2030, 1, 14);

    @Mock TripRepository trips;
    @Mock UserRepository users;
    @Mock PlaceRepository places;
    @Mock ItineraryDayRepository days;
    @InjectMocks TripService service;

    private final UUID tripId = UUID.randomUUID();
    private final AuthenticatedUser identity = new AuthenticatedUser("owner", "owner@example.invalid");

    private Trip loadTrip(boolean owned) {
        User user = mock(User.class);
        when(user.getId()).thenReturn(UUID.randomUUID());
        when(users.findByAuthUuid(identity.uid())).thenReturn(Optional.of(user));
        Trip trip = mock(Trip.class);
        lenient().when(trips.findById(tripId)).thenReturn(Optional.of(trip));
        when(trips.findForUpdate(tripId)).thenReturn(Optional.of(trip));
        User owner = user;
        if (!owned) {
            owner = mock(User.class);
            when(owner.getId()).thenReturn(UUID.randomUUID());
        }
        when(trip.getUser()).thenReturn(owner);
        return trip;
    }

    @Test
    void otherOwnerCannotReadImpactOrDeleteTrip() {
        loadTrip(false);
        assertThatThrownBy(() -> service.previewDeletion(tripId, identity, 0, 20))
                .isInstanceOf(TripException.class).hasMessage("TRIP_FORBIDDEN");
        assertThatThrownBy(() -> service.deleteTrip(tripId, identity, true))
                .isInstanceOf(TripException.class).hasMessage("TRIP_FORBIDDEN");
        verify(trips, never()).countItineraries(any());
        verify(trips, never()).delete(any(Trip.class));
    }

    @Test
    void onlyExplicitConfirmationDeletesTrip() {
        Trip trip = loadTrip(true);
        assertThatThrownBy(() -> service.deleteTrip(tripId, identity, false))
                .isInstanceOf(TripException.class).hasMessage("CONFIRMATION_REQUIRED");
        verify(trips, never()).delete(trip);
        service.deleteTrip(tripId, identity, true);
        verify(trips).delete(trip);
    }

    @Test
    void shrinkingPeriodWithItinerariesOutsideRejectsUpdateBeforeSaving() {
        Trip trip = loadTrip(true);
        when(trip.getStartDate()).thenReturn(START);
        when(trip.getEndDate()).thenReturn(END);
        var conflict = new ItineraryConflict(UUID.randomUUID(), "Porto", START.plusDays(3), END);
        when(trips.findItinerariesOutsidePeriod(tripId, START, START.plusDays(1))).thenReturn(List.of(conflict));

        var request = new UpdateTripRequest(null, null, null, START.plusDays(1), null);
        assertThatThrownBy(() -> service.updateTrip(tripId, request, identity))
                .isInstanceOfSatisfying(TripPeriodConflictException.class,
                        exception -> assertThat(exception.getConflicts()).containsExactly(conflict));
        verify(trip, never()).update(any(), any(), any(), any());
        verify(trips, never()).saveAndFlush(any());
    }

    @Test
    void unchangedPeriodSkipsItineraryCheck() {
        Trip trip = loadTrip(true);
        when(trip.getStartDate()).thenReturn(START);
        when(trip.getEndDate()).thenReturn(END);
        when(trips.saveAndFlush(trip)).thenReturn(trip);

        service.updateTrip(tripId, new UpdateTripRequest("Novo nome", null, null, null, null), identity);

        verify(trips, never()).findItinerariesOutsidePeriod(any(), any(), any());
        verify(trip).update("Novo nome", null, START, END);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void updateTrip_whenEitherBoundaryExcludesAPlannedDay_shouldRejectBeforeChangingDays(boolean movesStart) {
        Trip trip = loadTrip(true);
        when(trip.getStartDate()).thenReturn(START);
        when(trip.getEndDate()).thenReturn(END);
        LocalDate excluded = movesStart ? START : END;
        LocalDate newStart = movesStart ? START.plusDays(1) : START;
        LocalDate newEnd = movesStart ? END : END.minusDays(1);
        when(trips.findPlannedDatesOutsidePeriod(tripId, newStart, newEnd, LocalTime.of(8, 0), LocalTime.of(20, 0)))
                .thenReturn(List.of(excluded));
        var request = new UpdateTripRequest(null, null, movesStart ? newStart : null,
                movesStart ? null : newEnd, null);

        assertThatThrownBy(() -> service.updateTrip(tripId, request, identity))
                .isInstanceOfSatisfying(PlannedDatesConflictException.class,
                        exception -> assertThat(exception.dates()).containsExactly(excluded));
        verifyNoInteractions(days);
        verify(trip, never()).advanceItineraryRevision();
        verify(trips, never()).saveAndFlush(any());
    }
}
