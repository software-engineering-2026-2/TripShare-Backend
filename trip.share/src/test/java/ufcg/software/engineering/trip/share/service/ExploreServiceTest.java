package ufcg.software.engineering.trip.share.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static ufcg.software.engineering.trip.share.dto.ExternalPlaceData.SOURCE;
import static ufcg.software.engineering.trip.share.exceptions.ExploreException.Reason.DESTINATION_REQUIRED;
import static ufcg.software.engineering.trip.share.exceptions.ExploreException.Reason.INVALID_CATEGORY;
import static ufcg.software.engineering.trip.share.exceptions.ExploreException.Reason.ITINERARY_SELECTION_REQUIRED;
import static ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException.Reason.SOURCE_UNAVAILABLE;
import static ufcg.software.engineering.trip.share.exceptions.ItineraryException.Reason.ITINERARY_NOT_FOUND;
import static ufcg.software.engineering.trip.share.exceptions.TripException.Reason.TRIP_FORBIDDEN;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import ufcg.software.engineering.trip.share.dto.ExploreCardResponse;
import ufcg.software.engineering.trip.share.dto.ExploreCardResponse.OpeningHour;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData.Category;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData.Hours;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData.Location;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData.Photo;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData.RegularHour;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceSearchQuery;
import ufcg.software.engineering.trip.share.exceptions.ExploreException;
import ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException;
import ufcg.software.engineering.trip.share.exceptions.ItineraryException;
import ufcg.software.engineering.trip.share.exceptions.TripException;
import ufcg.software.engineering.trip.share.models.Interest;
import ufcg.software.engineering.trip.share.models.Itinerary;
import ufcg.software.engineering.trip.share.models.Place;
import ufcg.software.engineering.trip.share.models.Trip;
import ufcg.software.engineering.trip.share.models.User;
import ufcg.software.engineering.trip.share.repository.ItineraryDayRepository;
import ufcg.software.engineering.trip.share.repository.ItineraryRepository;
import ufcg.software.engineering.trip.share.repository.PlaceRepository;
import ufcg.software.engineering.trip.share.repository.TripRepository;
import ufcg.software.engineering.trip.share.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class ExploreServiceTest {
    private static final UUID TRIP_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID STOP_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final AuthenticatedUser IDENTITY = new AuthenticatedUser("uid", "owner@example.com");
    private static final LocalDate DATE = LocalDate.of(2026, 12, 1);
    private static final String MUSEUM = "4bf58dd8d48988d181941735";
    private static final String CAFE = "4bf58dd8d48988d16d941735";
    private static final String UNMAPPED = "4bf58dd8d48988d16c941735";

    @Mock private TripRepository tripRepository;
    @Mock private UserRepository userRepository;
    @Mock private ItineraryDayRepository dayRepository;
    @Mock private ItineraryRepository itineraryRepository;
    @Mock private PlaceRepository placeRepository;
    @Mock private ExternalPlaceClient externalPlaceClient;
    @Mock private User owner;

    private ExploreService service;

    @BeforeEach
    void setUp() {
        when(userRepository.findByAuthUuid(IDENTITY.uid())).thenReturn(Optional.of(owner));
        when(owner.getId()).thenReturn(UUID.fromString("30000000-0000-0000-0000-000000000001"));
        TripService tripService = new TripService(tripRepository, userRepository, placeRepository, dayRepository);
        service = new ExploreService(tripService, itineraryRepository, placeRepository, externalPlaceClient);
    }

    @Test
    void getTripExplore_withSelectedStop_usesItsCatalogCoordinatesBeforeFixedDestination() {
        Trip trip = ownedTripWithDestination(localPlace("Lisboa", "Lisboa", "PT"));
        Place stopPlace = localPlace("Sintra", "Lisboa", "PT");
        BigDecimal latitude = new BigDecimal("38.8");
        BigDecimal longitude = new BigDecimal("-9.4");
        ReflectionTestUtils.setField(stopPlace, "latitude", latitude);
        ReflectionTestUtils.setField(stopPlace, "longitude", longitude);
        when(itineraryRepository.findByIdAndTripId(STOP_ID, TRIP_ID))
                .thenReturn(Optional.of(itinerary(trip, stopPlace)));
        ExternalPlaceSearchQuery query = ExternalPlaceSearchQuery.byCoordinates(
                latitude, longitude, null, List.of(), 50);
        when(externalPlaceClient.searchPlaces(query)).thenReturn(List.of());

        assertThat(service.getTripExplore(TRIP_ID, STOP_ID, null, IDENTITY)).isEmpty();

        verify(externalPlaceClient).searchPlaces(query);
        verifyNoMoreInteractions(itineraryRepository, externalPlaceClient);
        verifyNoInteractions(placeRepository);
    }

    @Test
    void getTripExplore_withFixedDestination_usesTextWithoutLookingUpStops() {
        ownedTripWithDestination(localPlace("São Paulo", "SP", "BR"));
        ExternalPlaceSearchQuery query = ExternalPlaceSearchQuery.byNear("São Paulo, SP, BR", null, List.of(), 50);
        when(externalPlaceClient.searchPlaces(query)).thenReturn(List.of());

        assertThat(service.getTripExplore(TRIP_ID, null, null, IDENTITY)).isEmpty();

        verify(externalPlaceClient).searchPlaces(query);
        verifyNoInteractions(itineraryRepository, placeRepository);
    }

    @Test
    void getTripExplore_withOneSearchableStop_fallsBackToThatStop() {
        Trip trip = ownedTripWithDestination(localPlace("Sem país", null, null));
        when(itineraryRepository.findWithPlacesByTripId(TRIP_ID)).thenReturn(List.of(
                itinerary(trip, localPlace("Sem país", "Minas Gerais", null)),
                itinerary(trip, localPlace("Sintra", null, "PT"))));
        ExternalPlaceSearchQuery query = ExternalPlaceSearchQuery.byNear("Sintra, PT", null, List.of(), 50);
        when(externalPlaceClient.searchPlaces(query)).thenReturn(List.of());

        assertThat(service.getTripExplore(TRIP_ID, null, null, IDENTITY)).isEmpty();

        verify(externalPlaceClient).searchPlaces(query);
    }

    @Test
    void getTripExplore_withSeveralSearchableStops_requiresSelectionEvenWhenTheyShareAPlace() {
        Trip trip = ownedTripWithDestination(null);
        Place place = localPlace("Sintra", null, "PT");
        when(itineraryRepository.findWithPlacesByTripId(TRIP_ID))
                .thenReturn(List.of(itinerary(trip, place), itinerary(trip, place)));

        assertThatThrownBy(() -> service.getTripExplore(TRIP_ID, null, null, IDENTITY))
                .isInstanceOfSatisfying(ExploreException.class,
                        error -> assertThat(error.reason()).isEqualTo(ITINERARY_SELECTION_REQUIRED));
        verifyNoInteractions(externalPlaceClient, placeRepository);
    }

    @Test
    void getTripExplore_withoutSearchableDestination_returnsDestinationRequired() {
        Trip trip = ownedTripWithDestination(null);
        when(itineraryRepository.findWithPlacesByTripId(TRIP_ID))
                .thenReturn(List.of(itinerary(trip, localPlace("Sem país", null, null))));

        assertThatThrownBy(() -> service.getTripExplore(TRIP_ID, null, null, IDENTITY))
                .isInstanceOfSatisfying(ExploreException.class,
                        error -> assertThat(error.reason()).isEqualTo(DESTINATION_REQUIRED));
        verifyNoInteractions(externalPlaceClient, placeRepository);
    }

    @Test
    void getTripExplore_withSelectedStopWithoutCatalogPlace_doesNotFallBackToFixedDestination() {
        Trip trip = ownedTripWithDestination(localPlace("Lisboa", "Lisboa", "PT"));
        when(itineraryRepository.findByIdAndTripId(STOP_ID, TRIP_ID))
                .thenReturn(Optional.of(itinerary(trip, null)));

        assertThatThrownBy(() -> service.getTripExplore(TRIP_ID, STOP_ID, null, IDENTITY))
                .isInstanceOfSatisfying(ExploreException.class,
                        error -> assertThat(error.reason()).isEqualTo(DESTINATION_REQUIRED));
        verifyNoMoreInteractions(itineraryRepository);
        verifyNoInteractions(externalPlaceClient, placeRepository);
    }

    @Test
    void getTripExplore_withStopOutsideTrip_rejectsBeforeExternalSearch() {
        ownedTripWithDestination(localPlace("Lisboa", "Lisboa", "PT"));
        when(itineraryRepository.findByIdAndTripId(STOP_ID, TRIP_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTripExplore(TRIP_ID, STOP_ID, null, IDENTITY))
                .isInstanceOfSatisfying(ItineraryException.class,
                        error -> assertThat(error.reason()).isEqualTo(ITINERARY_NOT_FOUND));
        verifyNoMoreInteractions(itineraryRepository);
        verifyNoInteractions(externalPlaceClient, placeRepository);
    }

    @Test
    void getTripExplore_withAnotherOwnersTrip_rejectsBeforeStopLookupAndExternalSearch() {
        User differentOwner = mock(User.class);
        when(differentOwner.getId()).thenReturn(UUID.randomUUID());
        when(tripRepository.findById(TRIP_ID))
                .thenReturn(Optional.of(Trip.create(differentOwner, "Viagem", null, DATE, DATE)));

        assertThatThrownBy(() -> service.getTripExplore(TRIP_ID, STOP_ID, null, IDENTITY))
                .isInstanceOfSatisfying(TripException.class,
                        error -> assertThat(error.reason()).isEqualTo(TRIP_FORBIDDEN));
        verifyNoInteractions(itineraryRepository, externalPlaceClient, placeRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "123,456", "abc/def"})
    void getTripExplore_withInvalidCategory_rejectsBeforeExternalSearch(String category) {
        ownedTripWithDestination(localPlace("Lisboa", null, "PT"));

        assertThatThrownBy(() -> service.getTripExplore(TRIP_ID, null, category, IDENTITY))
                .isInstanceOfSatisfying(ExploreException.class,
                        error -> assertThat(error.reason()).isEqualTo(INVALID_CATEGORY));
        verifyNoInteractions(itineraryRepository, externalPlaceClient, placeRepository);
    }

    @ParameterizedTest
    @CsvSource({
            "BEACHES,4bf58dd8d48988d1e2941735",
            "TRAILS,4bf58dd8d48988d159941735",
            "RESTAURANTS,4bf58dd8d48988d16b941735",
            "RESTAURANTS,4bf58dd8d48988d145941735",
            "CAFES,4bf58dd8d48988d16d941735",
            "MUSEUMS,4bf58dd8d48988d190941735",
            "LANDMARKS,4bf58dd8d48988d12d941735",
            "WINERIES,4bf58dd8d48988d14b941735"
    })
    void getTripExplore_withSavedInterest_filtersUsingFoursquareTaxonomy(String interest, String category) {
        Trip trip = ownedTripWithDestination(localPlace("Lisboa", null, "PT"));
        saveInterest(trip, interest);
        when(externalPlaceClient.searchPlaces(argThat(query -> query.categories().contains(category))))
                .thenReturn(List.of(
                externalPlace("unknown", "Outra atração", UNMAPPED), externalPlace("match", "Atração", category)));

        assertThat(service.getTripExplore(TRIP_ID, null, null, IDENTITY))
                .extracting(ExploreCardResponse::externalId).containsExactly("match");

        verify(placeRepository).findBySourceAndExternalIdIn(SOURCE, List.of("match"));
        verify(placeRepository).findAddedExternalIdsByTrip(TRIP_ID, SOURCE, List.of("match"));
        verifyNoMoreInteractions(placeRepository, externalPlaceClient);
    }

    @Test
    void getTripExplore_withCategoryAndInterests_appliesBothAndPreservesOrderOfMatches() {
        Trip trip = ownedTripWithDestination(localPlace("Lisboa", null, "PT"));
        saveInterest(trip, "MUSEUMS");
        saveInterest(trip, "CAFES");
        ExternalPlaceSearchQuery query = ExternalPlaceSearchQuery.byNear("Lisboa, PT", null, List.of(UNMAPPED), 50);
        when(externalPlaceClient.searchPlaces(query)).thenReturn(List.of(
                externalPlace("second", "Café temático", UNMAPPED, CAFE),
                externalPlace("only-category", "Outro ponto", UNMAPPED),
                externalPlace("first", "Museu e atrações", UNMAPPED, MUSEUM)));

        assertThat(service.getTripExplore(TRIP_ID, null, " " + UNMAPPED + " ", IDENTITY))
                .extracting(ExploreCardResponse::externalId).containsExactly("second", "first");

        verify(placeRepository).findBySourceAndExternalIdIn(SOURCE, List.of("second", "first"));
        verifyNoMoreInteractions(externalPlaceClient);
    }

    @Test
    void getTripExplore_withoutSavedInterests_matchesExplicitUnmappedCategory() {
        ownedTripWithDestination(localPlace("Lisboa", null, "PT"));
        ExternalPlaceSearchQuery query = ExternalPlaceSearchQuery.byNear("Lisboa, PT", null, List.of(UNMAPPED), 50);
        when(externalPlaceClient.searchPlaces(query)).thenReturn(List.of(
                externalPlace("match", "Outra atração", UNMAPPED)));

        assertThat(service.getTripExplore(TRIP_ID, null, UNMAPPED, IDENTITY))
                .extracting(ExploreCardResponse::externalId).containsExactly("match");
    }

    @Test
    void getTripExplore_withParentCategory_keepsMatchingDescendantsReturnedByProvider() {
        Trip trip = ownedTripWithDestination(localPlace("Lisboa", null, "PT"));
        saveInterest(trip, "RESTAURANTS");
        String restaurant = "4d4b7105d754a06374d81259";
        String chineseRestaurant = "4bf58dd8d48988d145941735";
        ExternalPlaceSearchQuery query = ExternalPlaceSearchQuery.byNear("Lisboa, PT", null, List.of(restaurant), 50);
        when(externalPlaceClient.searchPlaces(query)).thenReturn(List.of(
                externalPlace("match", "Restaurante chinês", chineseRestaurant)));

        assertThat(service.getTripExplore(TRIP_ID, null, restaurant, IDENTITY))
                .extracting(ExploreCardResponse::externalId).containsExactly("match");
    }

    @Test
    void getTripExplore_withProviderAndCatalogData_mapsCardsAndScopesAlreadyAddedToTrip() {
        Place destination = localPlace("Lisboa", null, "PT");
        ownedTripWithDestination(destination);
        UUID otherTripId = UUID.randomUUID();
        Trip otherTrip = Trip.create(owner, "Outra viagem", null, DATE, DATE);
        ReflectionTestUtils.setField(otherTrip, "destination", destination);
        when(tripRepository.findById(otherTripId)).thenReturn(Optional.of(otherTrip));
        ExternalPlaceData full = new ExternalPlaceData("full", "Museu", null, null, null,
                new Location(null, null, null, null, null, List.of(" ", "Belém"), null),
                List.of(new Category(MUSEUM, "Museum", null, null)),
                new Hours("Fim de semana", null, null, List.of(
                        new RegularHour(6, "0900", "24:00"), new RegularHour(7, "2000", "0100"),
                        new RegularHour(0, "0900", "1700"), new RegularHour(2, "9999", null))),
                List.of(new Photo(null, null, null, null, null),
                        new Photo("photo", "https://example.com/", "/museu.jpg", 800, 600)),
                null, null, null, null, null, null);
        ExternalPlaceData sparse = externalPlace("sparse", "Praça");
        Place catalog = Place.create("Museu", SOURCE);
        ReflectionTestUtils.setField(catalog, "externalId", "full");
        ReflectionTestUtils.setField(catalog, "estimatedDurationMinutes", (short) 75);
        List<String> ids = List.of("full", "sparse");
        when(externalPlaceClient.searchPlaces(any())).thenReturn(List.of(full, sparse, externalPlace("", "Sem ID")));
        when(placeRepository.findBySourceAndExternalIdIn(SOURCE, ids)).thenReturn(List.of(catalog));
        when(placeRepository.findAddedExternalIdsByTrip(TRIP_ID, SOURCE, ids)).thenReturn(List.of("full"));
        when(placeRepository.findAddedExternalIdsByTrip(otherTripId, SOURCE, ids)).thenReturn(List.of());

        List<ExploreCardResponse> cards = service.getTripExplore(TRIP_ID, null, null, IDENTITY);
        List<ExploreCardResponse> otherCards = service.getTripExplore(otherTripId, null, null, IDENTITY);

        assertThat(cards).containsExactly(new ExploreCardResponse(SOURCE, "full", "Museu",
                        List.of(new ExploreCardResponse.Category(MUSEUM, "Museum")), "Belém",
                        "https://example.com/800x600/museu.jpg",
                        List.of(new OpeningHour(6, "09:00", "24:00"), new OpeningHour(7, "20:00", "01:00")),
                        "Fim de semana", (short) 75, true),
                new ExploreCardResponse(SOURCE, "sparse", "Praça", List.of(), null, null,
                        List.of(), null, null, false));
        assertThat(otherCards).extracting(ExploreCardResponse::alreadyAdded).containsExactly(false, false);
        verify(placeRepository).findAddedExternalIdsByTrip(TRIP_ID, SOURCE, ids);
        verify(placeRepository).findAddedExternalIdsByTrip(otherTripId, SOURCE, ids);
        verify(externalPlaceClient, times(2)).searchPlaces(any());
        verifyNoMoreInteractions(externalPlaceClient);
    }

    @Test
    void getTripExplore_withMoreThanFiftyResults_capsCardsWithoutReordering() {
        ownedTripWithDestination(localPlace("Lisboa", null, "PT"));
        List<ExternalPlaceData> matches = IntStream.rangeClosed(1, 55)
                .mapToObj(number -> externalPlace("place-" + number, "Atração " + number)).toList();
        when(externalPlaceClient.searchPlaces(any())).thenReturn(matches);

        assertThat(service.getTripExplore(TRIP_ID, null, null, IDENTITY))
                .extracting(ExploreCardResponse::externalId)
                .containsExactlyElementsOf(matches.subList(0, 50).stream().map(ExternalPlaceData::externalId).toList());
    }

    @Test
    void getTripExplore_withNoMatch_returnsEmptyWithoutCatalogLookup() {
        Trip trip = ownedTripWithDestination(localPlace("Lisboa", null, "PT"));
        saveInterest(trip, "MUSEUMS");
        when(externalPlaceClient.searchPlaces(any())).thenReturn(List.of(externalPlace("cafe", "Café", CAFE)));

        assertThat(service.getTripExplore(TRIP_ID, null, null, IDENTITY)).isEmpty();
        verifyNoInteractions(placeRepository);
    }

    @Test
    void getTripExplore_withProviderFailure_propagatesUnavailable() {
        ownedTripWithDestination(localPlace("Lisboa", null, "PT"));
        when(externalPlaceClient.searchPlaces(any())).thenThrow(new ExternalPlaceException(SOURCE_UNAVAILABLE));

        assertThatThrownBy(() -> service.getTripExplore(TRIP_ID, null, null, IDENTITY))
                .isInstanceOfSatisfying(ExternalPlaceException.class,
                        error -> assertThat(error.reason()).isEqualTo(SOURCE_UNAVAILABLE));
        verifyNoInteractions(placeRepository);
    }

    private Trip ownedTripWithDestination(Place destination) {
        Trip trip = Trip.create(owner, "Viagem", null, DATE, DATE);
        ReflectionTestUtils.setField(trip, "destination", destination);
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip));
        return trip;
    }

    private static Itinerary itinerary(Trip trip, Place place) {
        return Itinerary.create(trip, "Parada", null, place, DATE, DATE);
    }

    private static Place localPlace(String name, String region, String country) {
        Place place = Place.create(name, "MANUAL");
        ReflectionTestUtils.setField(place, "region", region);
        ReflectionTestUtils.setField(place, "countryCode", country);
        return place;
    }

    private static void saveInterest(Trip trip, String code) {
        Interest interest = mock(Interest.class);
        when(interest.getCode()).thenReturn(code);
        trip.getInterests().add(interest);
    }

    private static ExternalPlaceData externalPlace(String id, String name, String... categories) {
        List<Category> values = List.of(categories).stream().map(code -> new Category(code, null, null, null)).toList();
        return new ExternalPlaceData(id, name, null, null, null, null, values, null, null,
                null, null, null, null, null, null);
    }
}
