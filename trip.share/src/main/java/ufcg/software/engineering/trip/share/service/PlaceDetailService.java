package ufcg.software.engineering.trip.share.service;

import static ufcg.software.engineering.trip.share.exceptions.PlaceDetailException.Reason.*;

import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceDetails;
import ufcg.software.engineering.trip.share.dto.PlaceDetailResponse;
import ufcg.software.engineering.trip.share.exceptions.PlaceDetailException;
import ufcg.software.engineering.trip.share.models.Place;
import ufcg.software.engineering.trip.share.repository.PlaceOpeningHoursRepository;
import ufcg.software.engineering.trip.share.repository.PlaceRepository;

@Service
public class PlaceDetailService {
    private static final Pattern PLACE_ID = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern EXTERNAL_ID = Pattern.compile("[A-Za-z0-9_-]{1,128}");

    private final TripService trips;
    private final PlaceRepository places;
    private final PlaceOpeningHoursRepository openingHours;
    private final ExternalPlaceClient externalPlaces;

    public PlaceDetailService(TripService trips, PlaceRepository places, PlaceOpeningHoursRepository openingHours,
                              ExternalPlaceClient externalPlaces) {
        this.trips = trips;
        this.places = places;
        this.openingHours = openingHours;
        this.externalPlaces = externalPlaces;
    }

    @Transactional(readOnly = true)
    public PlaceDetailResponse getPlace(String placeId, AuthenticatedUser identity) {
        trips.activeUser(identity);
        if (!PLACE_ID.matcher(placeId).matches()) {
            throw new PlaceDetailException(INVALID_PLACE_ID);
        }
        return places.findById(UUID.fromString(placeId)).map(this::catalogDetail)
                .orElseThrow(() -> new PlaceDetailException(PLACE_NOT_FOUND));
    }

    public PlaceDetailResponse getExternalPlace(String source, String externalId, AuthenticatedUser identity) {
        trips.activeUser(identity);
        if (!ExternalPlaceData.SOURCE.equals(source)) {
            throw new PlaceDetailException(INVALID_SOURCE);
        }
        if (!EXTERNAL_ID.matcher(externalId).matches()) {
            throw new PlaceDetailException(INVALID_EXTERNAL_ID);
        }
        return places.findBySourceAndExternalId(source, externalId).map(this::catalogDetail)
                .orElseGet(() -> externalPlaces.findByExternalId(externalId)
                        .map(ExternalPlaceDetails::from)
                        .map(PlaceDetailResponse::from)
                        .orElseThrow(() -> new PlaceDetailException(PLACE_NOT_FOUND)));
    }

    private PlaceDetailResponse catalogDetail(Place place) {
        return PlaceDetailResponse.from(place, openingHours.findByPlaceIdOrderByWeekdayAscOpensAtAsc(place.getId()));
    }
}
