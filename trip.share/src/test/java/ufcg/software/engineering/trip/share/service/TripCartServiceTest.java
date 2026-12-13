package ufcg.software.engineering.trip.share.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;
import static ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse.WarningCode.DUPLICATE_PLACE;
import static ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse.WarningCode.OUTSIDE_DAY_WINDOW;
import static ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse.WarningCode.OVERLAP;
import static ufcg.software.engineering.trip.share.exceptions.CartItemException.Reason.INVALID_REQUEST;
import static ufcg.software.engineering.trip.share.exceptions.CartItemException.Reason.RESOURCE_NOT_FOUND;
import static ufcg.software.engineering.trip.share.exceptions.CartItemException.Reason.WARNINGS;
import static ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException.Reason.SOURCE_UNAVAILABLE;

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
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import tools.jackson.databind.json.JsonMapper;
import ufcg.software.engineering.trip.share.dto.AddCartItemRequest;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse.Warning;
import ufcg.software.engineering.trip.share.dto.CartItemTimeConstraintResponse.WarningCode;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData;
import ufcg.software.engineering.trip.share.dto.UpdateCartItemRequest;
import ufcg.software.engineering.trip.share.dto.UpdateCartItemTimeConstraintRequest;
import ufcg.software.engineering.trip.share.exceptions.CartItemException;
import ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException;
import ufcg.software.engineering.trip.share.exceptions.TripException;
import ufcg.software.engineering.trip.share.models.Activity;
import ufcg.software.engineering.trip.share.models.CartItem;
import ufcg.software.engineering.trip.share.models.Destination;
import ufcg.software.engineering.trip.share.models.ItineraryDay;
import ufcg.software.engineering.trip.share.models.Place;
import ufcg.software.engineering.trip.share.models.PlaceOpeningHours;
import ufcg.software.engineering.trip.share.models.TimeConstraint;
import ufcg.software.engineering.trip.share.models.TimeConstraintType;
import ufcg.software.engineering.trip.share.models.Trip;
import ufcg.software.engineering.trip.share.models.User;
import ufcg.software.engineering.trip.share.repository.ActivityRepository;
import ufcg.software.engineering.trip.share.repository.CartItemRepository;
import ufcg.software.engineering.trip.share.repository.ItineraryDayRepository;
import ufcg.software.engineering.trip.share.repository.PlaceOpeningHoursRepository;
import ufcg.software.engineering.trip.share.repository.PlaceRepository;

@ExtendWith(MockitoExtension.class)
class TripCartServiceTest {
    private static final UUID TRIP_ID = UUID.randomUUID();
    private static final UUID PLACE_ID = UUID.randomUUID();
    private static final UUID DAY_ID = UUID.randomUUID();
    private static final UUID ITEM_ID = UUID.randomUUID();
    private static final UUID DESTINATION_ID = UUID.fromString("90000000-0000-0000-0000-000000000001");
    private static final String SOURCE = ExternalPlaceData.SOURCE;
    private static final String EXTERNAL_ID = "museum-1";
    private static final LocalDate DATE = LocalDate.of(2030, 1, 10);
    private static final AuthenticatedUser OWNER = new AuthenticatedUser("owner", "owner@example.invalid");

    @Mock private TripService trips;
    @Mock private ItineraryDayRepository days;
    @Mock private PlaceRepository places;
    @Mock private PlaceOpeningHoursRepository openingHours;
    @Mock private CartItemRepository cart;
    @Mock private ActivityRepository activities;
    @Mock private ExternalPlaceClient provider;
    @Mock private PlatformTransactionManager transactions;
    @Mock private TransactionStatus transaction;

    private TripCartService service;
    private Trip trip;
    private ItineraryDay day;
    private Place place;

    @BeforeEach
    void setUp() {
        service = new TripCartService(trips, days, places, openingHours, cart, activities, provider,
                JsonMapper.builder().build(), transactions);
        trip = Trip.create(mock(User.class), "Viagem", null, DATE, DATE.plusDays(1));
        setField(trip, "id", TRIP_ID);
        day = ItineraryDay.create(trip, DATE);
        setField(day, "id", DAY_ID);
        place = Place.create("Museu", SOURCE);
        setField(place, "id", PLACE_ID);
    }

    @Test
    void rejectsInvalidReferenceDurationAndScheduleBeforeOpeningTransaction() {
        var requests = List.of(catalog(null, null, null, null), catalog(0, null, null, null),
                catalog(1441, null, null, null), catalog(60, null, LocalTime.NOON, null),
                catalog(60, DAY_ID, LocalTime.of(10, 0, 0, 1), null),
                new AddCartItemRequest(PLACE_ID, SOURCE, EXTERNAL_ID, 60, null, null, null),
                new AddCartItemRequest(null, "OTHER", EXTERNAL_ID, 60, null, null, null),
                new AddCartItemRequest(null, SOURCE, " ", 60, null, null, null),
                new AddCartItemRequest(null, null, EXTERNAL_ID, 60, null, null, null),
                new AddCartItemRequest(null, SOURCE, null, 60, null, null, null));

        for (var request : requests) {
            assertThat(assertThrows(CartItemException.class, () -> service.add(TRIP_ID, request, OWNER)).reason())
                    .isEqualTo(INVALID_REQUEST);
        }
        verifyNoInteractions(trips, days, places, provider, transactions, cart, activities);
    }

    @Test
    void addsToGlobalCartAtMinimumDurationAndCountsAfterSaving() {
        loadCatalog();
        saveCartItem(6);

        var response = service.add(TRIP_ID, catalog(1, null, null, null), OWNER);

        assertThat(response.cartItem().id()).isEqualTo(ITEM_ID);
        assertThat(response.cartItem().dayId()).isNull();
        assertThat(response.cartItem().placeId()).isEqualTo(PLACE_ID);
        assertThat(response.cartItem().durationMinutes()).isEqualTo((short) 1);
        assertThat(response.cartItem().timeConstraint()).isEqualTo(TimeConstraintType.FREE);
        assertThat(response.unallocatedCount()).isEqualTo(6);
        assertThat(response.activity()).isNull();
        assertThat(response.revision()).isNull();
        assertThat(trip.getItineraryRevision()).isZero();
        var order = inOrder(trips, cart, transactions);
        order.verify(transactions).getTransaction(any());
        order.verify(trips).ownedTripForUpdate(TRIP_ID, OWNER);
        order.verify(cart).findIdsByTripIdAndPlaceId(TRIP_ID, PLACE_ID);
        order.verify(cart).save(any(CartItem.class));
        order.verify(cart).countByTripId(TRIP_ID);
        order.verify(transactions).commit(transaction);
        verify(activities, never()).save(any(Activity.class));
    }

    @Test
    void addsToDayCartAtMaximumDurationWithoutChangingItineraryRevision() {
        loadCatalog();
        when(days.findByTripIdAndId(TRIP_ID, DAY_ID)).thenReturn(Optional.of(day));
        saveCartItem(1);

        var response = service.add(TRIP_ID, catalog(1440, DAY_ID, null, null), OWNER);

        assertThat(response.cartItem().dayId()).isEqualTo(DAY_ID);
        assertThat(response.cartItem().durationMinutes()).isEqualTo((short) 1440);
        assertThat(response.unallocatedCount()).isEqualTo(1);
        assertThat(trip.getItineraryRevision()).isZero();
        verify(activities, never()).save(any(Activity.class));
    }

    @Test
    void appendsActivityInAvailablePositionAndIgnoresPreexistingWarnings() {
        loadCatalog();
        when(days.findByTripIdAndId(TRIP_ID, DAY_ID)).thenReturn(Optional.of(day));
        LocalTime start = LocalTime.of(10, 0, 0, 123_456_000);
        Activity early = existing(LocalTime.of(7, 0), 30, 0);
        Activity adjacent = existing(start, 45, 2);
        when(activities.findByItineraryDayIdIn(List.of(DAY_ID))).thenReturn(List.of(adjacent, early));
        saveActivity(3);

        var response = service.add(TRIP_ID, catalog(60, DAY_ID, start.plusMinutes(45), null), OWNER);

        assertThat(response.activity().id()).isEqualTo(ITEM_ID);
        assertThat(response.activity().placeId()).isEqualTo(PLACE_ID);
        assertThat(response.activity().position()).isEqualTo(1);
        assertThat(response.activity().startsAt()).isEqualTo(start.plusMinutes(45));
        assertThat(response.activity().endsAt()).isEqualTo(DATE.atTime(start.plusMinutes(105)));
        assertThat(response.cartItem()).isNull();
        assertThat(response.revision()).isEqualTo(1);
        assertThat(trip.getItineraryRevision()).isEqualTo(1);
        assertThat(response.unallocatedCount()).isEqualTo(3);
        verify(activities, never()).deleteAll(any());
        verify(cart, never()).save(any(CartItem.class));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void reportsDuplicatesInEitherPlanningTable(boolean inCart) {
        loadCatalog();
        if (inCart) {
            when(cart.findIdsByTripIdAndPlaceId(TRIP_ID, PLACE_ID)).thenReturn(List.of(ITEM_ID));
        } else {
            when(activities.findIdsByTripIdAndPlaceId(TRIP_ID, PLACE_ID)).thenReturn(List.of(ITEM_ID));
        }

        var conflict = conflictFor(catalog(60, null, null, null));

        assertThat(conflict.revision()).isZero();
        assertThat(conflict.warnings()).containsExactly(new Warning(DUPLICATE_PLACE, null, List.of()));
        assertNothingSaved();
        verify(transactions).rollback(transaction);
    }

    @Test
    void secondUnconfirmedCommandSeesFirstInsertionAfterAcquiringTripLock() {
        loadCatalog();
        saveCartItem(1);
        when(cart.findIdsByTripIdAndPlaceId(TRIP_ID, PLACE_ID)).thenReturn(List.of(), List.of(ITEM_ID));
        var request = catalog(60, null, null, null);

        service.add(TRIP_ID, request, OWNER);
        var duplicate = conflictFor(request);

        assertThat(duplicate.warnings()).extracting(Warning::code).containsExactly(DUPLICATE_PLACE);
        var order = inOrder(trips, cart, transactions);
        order.verify(trips).ownedTripForUpdate(TRIP_ID, OWNER);
        order.verify(cart).findIdsByTripIdAndPlaceId(TRIP_ID, PLACE_ID);
        order.verify(cart).save(any(CartItem.class));
        order.verify(transactions).commit(transaction);
        order.verify(trips).ownedTripForUpdate(TRIP_ID, OWNER);
        order.verify(cart).findIdsByTripIdAndPlaceId(TRIP_ID, PLACE_ID);
        order.verify(transactions).rollback(transaction);
        verify(cart).save(any(CartItem.class));
    }

    @Test
    void acceptsDuplicateConfirmationOnceAndRejectsItAfterAnotherCartInsertion() {
        loadCatalog();
        UUID original = UUID.randomUUID();
        when(cart.findIdsByTripIdAndPlaceId(TRIP_ID, PLACE_ID))
                .thenReturn(List.of(original), List.of(original), List.of(original, ITEM_ID));
        saveCartItem(2);

        String confirmation = conflictFor(catalog(60, null, null, null)).confirmation();
        var confirmed = service.add(TRIP_ID, catalog(60, null, null, confirmation), OWNER);
        var stale = conflictFor(catalog(60, null, null, confirmation));

        assertThat(confirmed.unallocatedCount()).isEqualTo(2);
        assertThat(stale.confirmation()).isNotEqualTo(confirmation);
        assertThat(stale.warnings()).extracting(Warning::code).containsExactly(DUPLICATE_PLACE);
        verify(cart).save(any(CartItem.class));
    }

    @Test
    void combinesWarningsAndRequiresConfirmationOfTheSameCommandAndRevision() {
        loadCatalog();
        when(activities.findIdsByTripIdAndPlaceId(TRIP_ID, PLACE_ID)).thenReturn(List.of(ITEM_ID));
        when(days.findByTripIdAndId(TRIP_ID, DAY_ID)).thenReturn(Optional.of(day));
        when(activities.findByItineraryDayIdIn(List.of(DAY_ID)))
                .thenReturn(List.of(existing(LocalTime.of(8, 0), 60, 0)));
        LocalTime start = LocalTime.of(7, 45);

        var original = conflictFor(catalog(60, DAY_ID, start, null));
        var changed = conflictFor(catalog(61, DAY_ID, start, original.confirmation()));
        trip.advanceItineraryRevision();
        var stale = conflictFor(catalog(60, DAY_ID, start, original.confirmation()));
        assertNothingSaved();
        saveActivity(2);
        var accepted = service.add(TRIP_ID, catalog(60, DAY_ID, start, stale.confirmation()), OWNER);

        assertThat(original.warnings()).containsExactly(new Warning(DUPLICATE_PLACE, null, List.of()),
                new Warning(OUTSIDE_DAY_WINDOW, DAY_ID, List.of(1)), new Warning(OVERLAP, DAY_ID, List.of(1, 0)));
        assertThat(changed.confirmation()).isNotEqualTo(original.confirmation());
        assertThat(stale.revision()).isEqualTo(1);
        assertThat(stale.confirmation()).isNotEqualTo(original.confirmation());
        assertThat(accepted.revision()).isEqualTo(2);
        assertThat(accepted.activity().position()).isEqualTo(1);
    }

    @Test
    void doesNotCallProviderBeforeAuthorizingTrip() {
        var forbidden = new TripException(TripException.Reason.TRIP_FORBIDDEN);
        when(trips.ownedTrip(TRIP_ID, OWNER)).thenThrow(forbidden);

        assertThat(assertThrows(TripException.class, () -> service.add(TRIP_ID, external(null), OWNER)))
                .isSameAs(forbidden);
        verifyNoInteractions(provider, transactions, days, places, cart, activities);
    }

    @Test
    void doesNotCallProviderWhenDayIsFromAnotherTrip() {
        var exception = assertThrows(CartItemException.class, () -> service.add(TRIP_ID, external(DAY_ID), OWNER));

        assertThat(exception.reason()).isEqualTo(RESOURCE_NOT_FOUND);
        assertThat(exception).hasMessage("Day not found in this trip");
        verify(days).findByTripIdAndId(TRIP_ID, DAY_ID);
        verifyNoInteractions(provider, transactions, places, cart, activities);
    }

    @Test
    void revalidatesDayAfterFetchingExternalPlace() {
        lockTrip();
        when(days.findByTripIdAndId(TRIP_ID, DAY_ID)).thenReturn(Optional.of(day), Optional.empty());
        when(provider.findByExternalId(EXTERNAL_ID)).thenReturn(Optional.of(externalData(EXTERNAL_ID)));

        var exception = assertThrows(CartItemException.class, () -> service.add(TRIP_ID, external(DAY_ID), OWNER));

        assertThat(exception).hasMessage("Day not found in this trip");
        var order = inOrder(trips, days, provider, transactions);
        order.verify(trips).ownedTrip(TRIP_ID, OWNER);
        order.verify(days).findByTripIdAndId(TRIP_ID, DAY_ID);
        order.verify(provider).findByExternalId(EXTERNAL_ID);
        order.verify(transactions).getTransaction(any());
        order.verify(trips).ownedTripForUpdate(TRIP_ID, OWNER);
        order.verify(days).findByTripIdAndId(TRIP_ID, DAY_ID);
        order.verify(transactions).rollback(transaction);
        assertNothingSaved();
    }

    @Test
    void returnsNotFoundForMissingCatalogPlaceAndMissingProviderPlace() {
        lockTrip();

        var local = assertThrows(CartItemException.class,
                () -> service.add(TRIP_ID, catalog(60, null, null, null), OWNER));
        var external = assertThrows(CartItemException.class,
                () -> service.add(TRIP_ID, external(null), OWNER));

        assertThat(local.reason()).isEqualTo(RESOURCE_NOT_FOUND);
        assertThat(external.reason()).isEqualTo(RESOURCE_NOT_FOUND);
        verify(provider).findByExternalId(EXTERNAL_ID);
        assertNothingSaved();
    }

    @Test
    void communicatesProviderUnavailableOrMalformedDetailWithoutWriting() {
        when(provider.findByExternalId(EXTERNAL_ID)).thenThrow(new ExternalPlaceException(SOURCE_UNAVAILABLE))
                .thenReturn(Optional.of(externalData("different-id")));

        for (int attempt = 0; attempt < 2; attempt++) {
            assertThat(assertThrows(ExternalPlaceException.class,
                    () -> service.add(TRIP_ID, external(null), OWNER)).reason()).isEqualTo(SOURCE_UNAVAILABLE);
        }
        verifyNoInteractions(transactions, cart, activities);
    }

    @Test
    void reusesImportedPlaceWithoutCallingProvider() {
        lockTrip();
        when(places.findBySourceAndExternalId(SOURCE, EXTERNAL_ID)).thenReturn(Optional.of(place));
        saveCartItem(1);

        var response = service.add(TRIP_ID, external(null), OWNER);

        assertThat(response.cartItem().placeId()).isEqualTo(PLACE_ID);
        verifyNoInteractions(provider);
    }

    @Test
    void importsAfterOpeningTransactionWithTheTripDestinationAndUsesTheRowReturnedByTheDatabase() {
        lockTrip();
        Destination destination = Destination.create("TEST", "city", "Cidade", null, null, "BR",
                BigDecimal.ONE, BigDecimal.ONE);
        setField(destination, "id", DESTINATION_ID);
        setField(trip, "destination", destination);
        when(places.findBySourceAndExternalId(SOURCE, EXTERNAL_ID))
                .thenReturn(Optional.empty(), Optional.empty(), Optional.of(place));
        when(provider.findByExternalId(EXTERNAL_ID)).thenReturn(Optional.of(externalData(EXTERNAL_ID)));
        saveCartItem(1);

        var response = service.add(TRIP_ID, external(null), OWNER);

        assertThat(response.cartItem().placeId()).isEqualTo(PLACE_ID);
        var order = inOrder(provider, transactions, trips, places, cart);
        order.verify(provider).findByExternalId(EXTERNAL_ID);
        order.verify(transactions).getTransaction(any());
        order.verify(trips).ownedTripForUpdate(TRIP_ID, OWNER);
        order.verify(places).insertExternalPlace(SOURCE, EXTERNAL_ID, "Nome da fonte", "Descrição", null, null,
                null, null, null, null, null, null, null, null, DESTINATION_ID);
        order.verify(places).findBySourceAndExternalId(SOURCE, EXTERNAL_ID);
        order.verify(cart).save(any(CartItem.class));
    }

    @Test
    void keepsExternalPlaceUnimportedWhenAnOutOfWindowAdditionRequiresConfirmation() {
        lockTrip();
        when(days.findByTripIdAndId(TRIP_ID, DAY_ID)).thenReturn(Optional.of(day));
        when(provider.findByExternalId(EXTERNAL_ID)).thenReturn(Optional.of(externalData(EXTERNAL_ID)));
        var request = new AddCartItemRequest(null, SOURCE, EXTERNAL_ID, 1440, DAY_ID, LocalTime.NOON, null);

        var conflict = conflictFor(request);

        assertThat(conflict.warnings()).containsExactly(new Warning(OUTSIDE_DAY_WINDOW, DAY_ID, List.of(0)));
        verify(places, never()).insertExternalPlace(any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any(), any());
        assertNothingSaved();
    }

    @Test
    void importsPlaceWithoutDestinationWhenTheTripHasNone() {
        lockTrip();
        when(places.findBySourceAndExternalId(SOURCE, EXTERNAL_ID))
                .thenReturn(Optional.empty(), Optional.empty(), Optional.of(place));
        when(provider.findByExternalId(EXTERNAL_ID)).thenReturn(Optional.of(externalData(EXTERNAL_ID)));
        saveCartItem(1);

        service.add(TRIP_ID, external(null), OWNER);

        verify(places).insertExternalPlace(SOURCE, EXTERNAL_ID, "Nome da fonte", "Descrição", null, null,
                null, null, null, null, null, null, null, null, null);
    }

    @Test
    void listsEmptyCartAndPartitionsGlobalAndDayItemsOrderedByDate() {
        when(cart.findByTripIdWithDayAndPlaceOrderByCreatedAtAscIdAsc(TRIP_ID)).thenReturn(List.of());
        var empty = service.list(TRIP_ID, OWNER);
        assertThat(empty.unallocatedCount()).isZero();
        assertThat(empty.global()).isEmpty();
        assertThat(empty.days()).isEmpty();

        ItineraryDay secondDay = ItineraryDay.create(trip, DATE.plusDays(1));
        setField(secondDay, "id", UUID.randomUUID());
        CartItem manualGlobal = cartItem(null, null, "Mirante", 60,
                new TimeConstraint(TimeConstraintType.WINDOW, LocalTime.of(17, 0), LocalTime.of(19, 0)));
        CartItem dayTwoItem = cartItem(secondDay, place, "Dia 2", 45, TimeConstraint.free());
        CartItem dayOneItem = cartItem(day, place, "Dia 1", 90, TimeConstraint.free());
        when(cart.findByTripIdWithDayAndPlaceOrderByCreatedAtAscIdAsc(TRIP_ID))
                .thenReturn(List.of(manualGlobal, dayTwoItem, dayOneItem));

        var listed = service.list(TRIP_ID, OWNER);

        assertThat(listed.unallocatedCount()).isEqualTo(3);
        assertThat(listed.global()).hasSize(1);
        assertThat(listed.global().get(0).placeId()).isNull();
        assertThat(listed.global().get(0).timeConstraint()).isEqualTo(TimeConstraintType.WINDOW);
        assertThat(listed.global().get(0).constraintStart()).isEqualTo(LocalTime.of(17, 0));
        assertThat(listed.global().get(0).constraintEnd()).isEqualTo(LocalTime.of(19, 0));
        assertThat(listed.days()).extracting(d -> d.date()).containsExactly(DATE, DATE.plusDays(1));
        assertThat(listed.days().get(0).items()).extracting(i -> i.name()).containsExactly("Dia 1");
        assertThat(listed.days().get(1).items()).extracting(i -> i.name()).containsExactly("Dia 2");
    }

    @Test
    void updatesCartItemDayAndDurationUnderTripLock() {
        lockTrip();
        CartItem item = cartItem(null, place, "Museu", 60, TimeConstraint.free());
        when(cart.findByTripIdAndId(TRIP_ID, ITEM_ID)).thenReturn(Optional.of(item));
        when(days.findByTripIdAndId(TRIP_ID, DAY_ID)).thenReturn(Optional.of(day));
        when(cart.save(item)).thenReturn(item);
        when(cart.countByTripId(TRIP_ID)).thenReturn(2L);

        var updated = service.update(TRIP_ID, ITEM_ID, new UpdateCartItemRequest(DAY_ID, 120), OWNER);

        assertThat(updated.cartItem().dayId()).isEqualTo(DAY_ID);
        assertThat(updated.cartItem().durationMinutes()).isEqualTo((short) 120);
        assertThat(updated.unallocatedCount()).isEqualTo(2);
        assertThat(trip.getItineraryRevision()).isZero();
    }

    @Test
    void rejectsInvalidDurationAndDurationLongerThanExistingWindow() {
        for (int bad : List.of(0, -10, 1441)) {
            assertThat(assertThrows(CartItemException.class,
                    () -> service.update(TRIP_ID, ITEM_ID, new UpdateCartItemRequest(null, bad), OWNER)).reason())
                    .isEqualTo(INVALID_REQUEST);
        }
        verifyNoInteractions(trips, cart, transactions);

        lockTrip();
        CartItem constrained = cartItem(day, place, "Museu", 60,
                new TimeConstraint(TimeConstraintType.WINDOW, LocalTime.of(14, 0), LocalTime.of(15, 0)));
        when(cart.findByTripIdAndId(TRIP_ID, ITEM_ID)).thenReturn(Optional.of(constrained));

        var ex = assertThrows(CartItemException.class,
                () -> service.update(TRIP_ID, ITEM_ID, new UpdateCartItemRequest(null, 61), OWNER));
        assertThat(ex.reason()).isEqualTo(INVALID_REQUEST);
        assertThat(constrained.getDurationMinutes()).isEqualTo((short) 60);
        verify(cart, never()).save(any());
    }

    @Test
    void deletesCartItemUnderTripLockAndReturnsNotFoundWhenMissing() {
        lockTrip();
        CartItem item = cartItem(null, place, "Museu", 60, TimeConstraint.free());
        when(cart.findByTripIdAndId(TRIP_ID, ITEM_ID)).thenReturn(Optional.of(item), Optional.empty());

        service.delete(TRIP_ID, ITEM_ID, OWNER);
        verify(cart).delete(item);

        var missing = assertThrows(CartItemException.class, () -> service.delete(TRIP_ID, ITEM_ID, OWNER));
        assertThat(missing.reason()).isEqualTo(RESOURCE_NOT_FOUND);
    }

    @Test
    void rejectsInvalidTimeConstraintCombinationsBeforeOpeningTransaction() {
        var invalid = List.of(
                new UpdateCartItemTimeConstraintRequest(null, null, null),
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.FREE, LocalTime.of(9, 0), null),
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.FREE, null, LocalTime.of(10, 0)),
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.FIXED_START, null, null),
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.FIXED_START, LocalTime.of(9, 0), LocalTime.of(10, 0)),
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.WINDOW, LocalTime.of(9, 0), null),
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.WINDOW, null, LocalTime.of(10, 0)),
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.WINDOW, LocalTime.of(10, 0), LocalTime.of(10, 0)),
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.WINDOW, LocalTime.of(11, 0), LocalTime.of(10, 0)),
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.FIXED_START, LocalTime.of(10, 0, 0, 1), null));

        for (var request : invalid) {
            assertThat(assertThrows(CartItemException.class,
                    () -> service.updateTimeConstraint(TRIP_ID, ITEM_ID, request, OWNER)).reason())
                    .isEqualTo(INVALID_REQUEST);
        }
        verifyNoInteractions(trips, cart, openingHours, transactions);
    }

    @Test
    void acceptsWindowEqualToDurationAndRejectsOneMinuteShorter() {
        lockTrip();
        CartItem item = cartItem(day, place, "Museu", 60, TimeConstraint.free());
        when(cart.findByTripIdAndId(TRIP_ID, ITEM_ID)).thenReturn(Optional.of(item));
        when(cart.save(item)).thenReturn(item);
        when(openingHours.findByPlaceIdOrderByWeekdayAscOpensAtAsc(PLACE_ID)).thenReturn(List.of());

        var shorter = assertThrows(CartItemException.class, () -> service.updateTimeConstraint(TRIP_ID, ITEM_ID,
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.WINDOW, LocalTime.of(14, 0), LocalTime.of(14, 59)),
                OWNER));
        assertThat(shorter.reason()).isEqualTo(INVALID_REQUEST);
        assertThat(item.getTimeConstraint().type()).isEqualTo(TimeConstraintType.FREE);

        var exact = service.updateTimeConstraint(TRIP_ID, ITEM_ID,
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.WINDOW, LocalTime.of(14, 0), LocalTime.of(15, 0)),
                OWNER);
        assertThat(exact.cartItem().timeConstraint()).isEqualTo(TimeConstraintType.WINDOW);
        assertThat(exact.cartItem().constraintStart()).isEqualTo(LocalTime.of(14, 0));
        assertThat(exact.cartItem().constraintEnd()).isEqualTo(LocalTime.of(15, 0));
        assertThat(exact.warnings()).isEmpty();
    }

    @Test
    void checksOpeningHoursForDayGlobalAndAfterMidnightIntervals() {
        lockTrip();
        // DATE = 2030-01-10 is Thursday (weekday 4)
        CartItem item = cartItem(day, place, "Bar", 60, TimeConstraint.free());
        when(cart.findByTripIdAndId(TRIP_ID, ITEM_ID)).thenReturn(Optional.of(item));
        when(cart.save(item)).thenReturn(item);
        PlaceOpeningHours thursdayNight = openingHour((short) 4, LocalTime.of(18, 0), LocalTime.of(2, 0));
        when(openingHours.findByPlaceIdOrderByWeekdayAscOpensAtAsc(PLACE_ID)).thenReturn(List.of(thursdayNight));

        var outside = service.updateTimeConstraint(TRIP_ID, ITEM_ID,
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.FIXED_START, LocalTime.of(10, 0), null), OWNER);
        assertThat(outside.warnings()).containsExactly(WarningCode.OUTSIDE_OPENING_HOURS);
        assertThat(outside.cartItem().timeConstraint()).isEqualTo(TimeConstraintType.FIXED_START);

        var insideLate = service.updateTimeConstraint(TRIP_ID, ITEM_ID,
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.FIXED_START, LocalTime.of(23, 30), null), OWNER);
        assertThat(insideLate.warnings()).isEmpty();

        // Friday (weekday 5) early morning carryover from Thursday 18:00-02:00
        ItineraryDay friday = ItineraryDay.create(trip, DATE.plusDays(1));
        setField(friday, "id", UUID.randomUUID());
        item.assignDay(friday);
        var carryover = service.updateTimeConstraint(TRIP_ID, ITEM_ID,
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.FIXED_START, LocalTime.of(0, 30), null), OWNER);
        assertThat(carryover.warnings()).isEmpty();

        // Global item checks across all trip days (Thu + Fri)
        item.assignDay(null);
        when(days.findByTripIdOrderByDayAsc(TRIP_ID)).thenReturn(List.of(day, friday));
        var globalFits = service.updateTimeConstraint(TRIP_ID, ITEM_ID,
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.WINDOW, LocalTime.of(17, 0), LocalTime.of(19, 30)), OWNER);
        assertThat(globalFits.warnings()).isEmpty();

        var globalMisses = service.updateTimeConstraint(TRIP_ID, ITEM_ID,
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.WINDOW, LocalTime.of(10, 0), LocalTime.of(12, 0)), OWNER);
        assertThat(globalMisses.warnings()).containsExactly(WarningCode.OUTSIDE_OPENING_HOURS);

        // Resetting to FREE clears times and never warns
        var reset = service.updateTimeConstraint(TRIP_ID, ITEM_ID,
                new UpdateCartItemTimeConstraintRequest(TimeConstraintType.FREE, null, null), OWNER);
        assertThat(reset.cartItem().timeConstraint()).isEqualTo(TimeConstraintType.FREE);
        assertThat(reset.cartItem().constraintStart()).isNull();
        assertThat(reset.cartItem().constraintEnd()).isNull();
        assertThat(reset.warnings()).isEmpty();
    }

    private CartItem cartItem(ItineraryDay assignedDay, Place itemPlace, String name, int duration,
                              TimeConstraint constraint) {
        var details = new Activity.Details(itemPlace, name, null, null, null, (short) duration, null, false, constraint);
        CartItem item = CartItem.create(trip, assignedDay, details);
        setField(item, "id", ITEM_ID);
        return item;
    }

    private PlaceOpeningHours openingHour(short weekday, LocalTime opensAt, LocalTime closesAt) {
        PlaceOpeningHours hours = mock(PlaceOpeningHours.class);
        when(hours.getWeekday()).thenReturn(weekday);
        when(hours.getOpensAt()).thenReturn(opensAt);
        when(hours.getClosesAt()).thenReturn(closesAt);
        return hours;
    }

    private void loadCatalog() {
        lockTrip();
        when(places.findById(PLACE_ID)).thenReturn(Optional.of(place));
    }

    private void lockTrip() {
        when(transactions.getTransaction(any())).thenReturn(transaction);
        when(trips.ownedTripForUpdate(TRIP_ID, OWNER)).thenReturn(trip);
    }

    private void saveCartItem(long count) {
        when(cart.save(any(CartItem.class))).thenAnswer(call -> {
            CartItem item = call.getArgument(0);
            setField(item, "id", ITEM_ID);
            return item;
        });
        when(cart.countByTripId(TRIP_ID)).thenReturn(count);
    }

    private void saveActivity(long count) {
        when(activities.save(any(Activity.class))).thenAnswer(call -> {
            Activity activity = call.getArgument(0);
            setField(activity, "id", ITEM_ID);
            return activity;
        });
        when(cart.countByTripId(TRIP_ID)).thenReturn(count);
    }

    private void assertNothingSaved() {
        verify(cart, never()).save(any(CartItem.class));
        verify(activities, never()).save(any(Activity.class));
        verify(cart, never()).countByTripId(TRIP_ID);
    }

    private CartItemException conflictFor(AddCartItemRequest request) {
        var exception = assertThrows(CartItemException.class, () -> service.add(TRIP_ID, request, OWNER));
        assertThat(exception.reason()).isEqualTo(WARNINGS);
        assertThat(exception.confirmation()).matches("[0-9a-f]{64}");
        return exception;
    }

    private Activity existing(LocalTime startsAt, int minutes, int position) {
        var details = new Activity.Details(null, "Atividade existente", null, null, null,
                (short) minutes, null, false, TimeConstraint.free());
        var activity = Activity.create(day, startsAt, position, details);
        setField(activity, "id", UUID.randomUUID());
        return activity;
    }

    private static AddCartItemRequest catalog(Integer duration, UUID dayId, LocalTime startsAt, String confirmation) {
        return new AddCartItemRequest(PLACE_ID, null, null, duration, dayId, startsAt, confirmation);
    }

    private static AddCartItemRequest external(UUID dayId) {
        return new AddCartItemRequest(null, SOURCE, EXTERNAL_ID, 60, dayId, null, null);
    }

    private static ExternalPlaceData externalData(String externalId) {
        return new ExternalPlaceData(externalId, "Nome da fonte", "Descrição", BigDecimal.ONE, null, null,
                null, null, 10, null, null, null, null, null);
    }
}
