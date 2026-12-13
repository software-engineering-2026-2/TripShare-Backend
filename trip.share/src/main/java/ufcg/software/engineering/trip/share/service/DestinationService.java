package ufcg.software.engineering.trip.share.service;

import static ufcg.software.engineering.trip.share.dto.ExternalDestinationData.SOURCE;
import static ufcg.software.engineering.trip.share.exceptions.DestinationException.Reason.DESTINATION_NOT_FOUND;
import static ufcg.software.engineering.trip.share.exceptions.DestinationException.Reason.INVALID_REQUEST;
import static ufcg.software.engineering.trip.share.exceptions.DestinationException.Reason.INVALID_SEARCH;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import ufcg.software.engineering.trip.share.dto.CreateDestinationRequest;
import ufcg.software.engineering.trip.share.dto.DestinationOptionResponse;
import ufcg.software.engineering.trip.share.dto.DestinationResponse;
import ufcg.software.engineering.trip.share.dto.ExternalDestinationData;
import ufcg.software.engineering.trip.share.exceptions.DestinationException;
import ufcg.software.engineering.trip.share.models.Country;
import ufcg.software.engineering.trip.share.models.Destination;
import ufcg.software.engineering.trip.share.models.User;
import ufcg.software.engineering.trip.share.repository.CountryRepository;
import ufcg.software.engineering.trip.share.repository.DestinationRepository;
import ufcg.software.engineering.trip.share.service.utils.SearchCache;

/**
 * Finds and saves destinations (RF-04). Methods are not transactional on purpose: the provider must not be
 * called while a database transaction is open, and each repository call is atomic by itself.
 */
@Service
public class DestinationService {
    private static final int MAX_OPTIONS = 10;
    private static final int MAX_CACHED_SEARCHES = 1_000;
    private static final Duration CACHE_DURATION = Duration.ofHours(6);
    private static final int MAX_TEXT_LENGTH = 120;
    private static final Pattern COUNTRY_CODE = Pattern.compile("[A-Z]{2}");
    private static final Pattern PROVIDER_ID = Pattern.compile("[1-9][0-9]*");

    private record SearchKey(String text, String country) {
    }

    private final TripService tripService;
    private final DestinationRepository destinations;
    private final CountryRepository countries;
    private final DestinationClient provider;
    private final SearchCache<SearchKey, ExternalDestinationData> cache =
            new SearchCache<>(MAX_CACHED_SEARCHES, CACHE_DURATION, Clock.systemUTC());

    public DestinationService(TripService tripService, DestinationRepository destinations,
                              CountryRepository countries, DestinationClient provider) {
        this.tripService = tripService;
        this.destinations = destinations;
        this.countries = countries;
        this.provider = provider;
    }

    /** Saved destinations first; the provider only when none matches or the user asks for more. */
    public List<DestinationOptionResponse> search(String query, String country, String more,
                                                  AuthenticatedUser identity) {
        User user = tripService.activeUser(identity);
        String text = searchText(query);
        String countryCode = searchCountry(country);
        boolean searchMore = searchMore(more);
        if (countryCode != null && !countries.existsById(countryCode)) {
            return List.of();
        }
        if (!searchMore) {
            List<Destination> saved = destinations.findVisibleByNamePrefix(escapeWildcards(text),
                    countryCode == null ? "" : countryCode, user.getId(), Limit.of(MAX_OPTIONS));
            if (!saved.isEmpty()) {
                Map<String, String> names = countryNames(saved.stream().map(Destination::getCountryCode).toList());
                return saved.stream()
                        .map(option -> DestinationOptionResponse.from(option, names.get(option.getCountryCode())))
                        .toList();
            }
        }
        return searchProvider(text, countryCode);
    }

    public DestinationResponse create(CreateDestinationRequest request, AuthenticatedUser identity) {
        User user = tripService.activeUser(identity);
        boolean manual = request.externalId() == null || request.externalId().isBlank();
        return DestinationResponse.from(manual ? createManual(request, user) : saveFromProvider(request));
    }

    private List<DestinationOptionResponse> searchProvider(String text, String country) {
        List<ExternalDestinationData> found = cache.get(new SearchKey(text.toLowerCase(Locale.ROOT), country), () -> {
            List<ExternalDestinationData> results = provider.search(text, country);
            Map<String, String> known = countryNames(
                    results.stream().map(ExternalDestinationData::countryCode).toList());
            return results.stream().filter(option -> known.containsKey(option.countryCode())).toList();
        });
        Map<String, String> names = countryNames(found.stream().map(ExternalDestinationData::countryCode).toList());
        Map<String, UUID> savedIds = destinations.findBySourceAndExternalIdIn(SOURCE,
                        found.stream().map(ExternalDestinationData::externalId).toList()).stream()
                .collect(Collectors.toMap(Destination::getExternalId, Destination::getId));
        return found.stream().map(option -> DestinationOptionResponse.from(
                option, savedIds.get(option.externalId()), names.get(option.countryCode()))).toList();
    }

    private Destination saveFromProvider(CreateDestinationRequest request) {
        String externalId = request.externalId();
        if (!SOURCE.equals(request.source()) || !PROVIDER_ID.matcher(externalId).matches()) {
            throw new DestinationException(INVALID_REQUEST);
        }
        Optional<Destination> saved = destinations.findBySourceAndExternalId(SOURCE, externalId);
        if (saved.isPresent()) {
            return saved.get();
        }
        ExternalDestinationData found = provider.findById(externalId)
                .filter(option -> countries.existsById(option.countryCode()))
                .orElseThrow(() -> new DestinationException(DESTINATION_NOT_FOUND));
        try {
            return destinations.saveAndFlush(Destination.create(SOURCE, externalId, found.name(), found.municipality(),
                    found.region(), found.countryCode(), found.latitude(), found.longitude()));
        } catch (DataIntegrityViolationException exception) {
            // Another user saved the same destination first; use that row.
            return destinations.findBySourceAndExternalId(SOURCE, externalId).orElseThrow(() -> exception);
        }
    }

    private Destination createManual(CreateDestinationRequest request, User author) {
        String name = manualText(request.name());
        String municipality = manualText(request.municipality());
        String region = manualText(request.region());
        String country = manualText(request.countryCode());
        if (name == null || country == null || isOutside(request.latitude(), 90)
                || isOutside(request.longitude(), 180)) {
            throw new DestinationException(INVALID_REQUEST);
        }
        country = country.toUpperCase(Locale.ROOT);
        if (!COUNTRY_CODE.matcher(country).matches() || !countries.existsById(country)) {
            throw new DestinationException(INVALID_REQUEST);
        }
        return destinations.saveAndFlush(Destination.createManual(author, name, municipality, region, country,
                request.latitude(), request.longitude()));
    }

    private Map<String, String> countryNames(Collection<String> codes) {
        return countries.findAllById(codes.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(Country::getCode, Country::getName));
    }

    private static String searchText(String query) {
        String text = query == null ? "" : query.strip();
        if (text.length() < 3 || text.length() > 100) {
            throw new DestinationException(INVALID_SEARCH);
        }
        return text;
    }

    private static String searchCountry(String country) {
        if (country == null || country.isEmpty()) {
            return null;
        }
        String code = country.toUpperCase(Locale.ROOT);
        if (!COUNTRY_CODE.matcher(code).matches()) {
            throw new DestinationException(INVALID_SEARCH);
        }
        return code;
    }

    private static boolean searchMore(String more) {
        if (more == null || more.isEmpty() || more.equalsIgnoreCase("false")) {
            return false;
        }
        if (!more.equalsIgnoreCase("true")) {
            throw new DestinationException(INVALID_SEARCH);
        }
        return true;
    }

    private static String escapeWildcards(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    /** Trims the text; blank becomes null. */
    private static String manualText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();
        if (text.length() > MAX_TEXT_LENGTH) {
            throw new DestinationException(INVALID_REQUEST);
        }
        return text;
    }

    private static boolean isOutside(BigDecimal coordinate, int limit) {
        return coordinate == null || coordinate.abs().compareTo(BigDecimal.valueOf(limit)) > 0;
    }
}
