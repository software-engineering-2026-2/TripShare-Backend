package ufcg.software.engineering.trip.share.exceptions;

import java.sql.SQLException;
import java.util.Set;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import ufcg.software.engineering.trip.share.dto.GenerateItineraryResponse.ReplacementConflict;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse;
import ufcg.software.engineering.trip.share.dto.DailyItineraryConflictResponse;
import ufcg.software.engineering.trip.share.dto.ErrorResponse;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(AuthException.class)
    public ResponseEntity<ErrorResponse> authentication(AuthException exception) {
        return switch (exception.reason()) {
            case UID_MISMATCH -> error(HttpStatus.UNAUTHORIZED, "UID does not match the Firebase token");
            case INVALID_EMAIL -> error(HttpStatus.BAD_REQUEST, "Firebase token must contain a valid email");
            case TERMS_NOT_ACCEPTED -> error(HttpStatus.BAD_REQUEST, "Current terms must be accepted");
            case USER_NOT_FOUND -> error(HttpStatus.NOT_FOUND, "User profile not found");
            case USER_SUSPENDED -> error(HttpStatus.FORBIDDEN, "User is suspended");
            case DUPLICATE_USER -> error(HttpStatus.CONFLICT, "UID, email or username already registered");
        };
    }

    @ExceptionHandler(ExternalPlaceException.class)
    public ResponseEntity<ErrorResponse> externalPlace(ExternalPlaceException exception) {
        return switch (exception.reason()) {
            case SOURCE_UNAVAILABLE -> error(HttpStatus.SERVICE_UNAVAILABLE, "External place source unavailable");
        };
    }

    @ExceptionHandler(PlaceDetailException.class)
    public ResponseEntity<ErrorResponse> placeDetail(PlaceDetailException exception) {
        return switch (exception.reason()) {
            case INVALID_PLACE_ID -> error(HttpStatus.BAD_REQUEST, "Invalid place ID");
            case INVALID_SOURCE -> error(HttpStatus.BAD_REQUEST, "Unsupported place source");
            case INVALID_EXTERNAL_ID -> error(HttpStatus.BAD_REQUEST, "Invalid external place ID");
            case PLACE_NOT_FOUND -> error(HttpStatus.NOT_FOUND, "Place not found");
        };
    }

    @ExceptionHandler(DestinationException.class)
    public ResponseEntity<ErrorResponse> destination(DestinationException exception) {
        return switch (exception.reason()) {
            case INVALID_SEARCH -> error(HttpStatus.BAD_REQUEST, "Invalid search parameters");
            case INVALID_REQUEST -> error(HttpStatus.BAD_REQUEST, "Invalid request body");
            case DESTINATION_NOT_FOUND -> error(HttpStatus.NOT_FOUND, "Destination not found");
        };
    }

    @ExceptionHandler(ExploreException.class)
    public ResponseEntity<ErrorResponse> explore(ExploreException exception) {
        return switch (exception.reason()) {
            case INVALID_CATEGORY -> error(HttpStatus.BAD_REQUEST, "Invalid category");
            case DESTINATION_REQUIRED -> error(HttpStatus.CONFLICT, "No searchable destination for this trip");
            case ITINERARY_SELECTION_REQUIRED -> error(HttpStatus.CONFLICT, "Select an itinerary to explore");
        };
    }

    @ExceptionHandler(CartItemException.class)
    public ResponseEntity<?> cartItem(CartItemException exception) {
        return switch (exception.reason()) {
            case INVALID_REQUEST -> error(HttpStatus.BAD_REQUEST, exception.getMessage());
            case RESOURCE_NOT_FOUND -> error(HttpStatus.NOT_FOUND, exception.getMessage());
            case WARNINGS -> ResponseEntity.status(HttpStatus.CONFLICT).body(
                    new CartItemAdditionConflictResponse(409, exception.getMessage(), exception.revision(),
                            exception.confirmation(), exception.warnings()));
        };
    }

    @ExceptionHandler(TripException.class)
    public ResponseEntity<ErrorResponse> trip(TripException exception) {
        return switch (exception.reason()) {
            case INVALID_PAGINATION -> error(HttpStatus.BAD_REQUEST, "Invalid pagination parameters");
            case CONFIRMATION_REQUIRED -> error(HttpStatus.BAD_REQUEST, "Trip deletion requires explicit confirmation");
            case INVALID_PERIOD -> error(HttpStatus.BAD_REQUEST, "End date cannot be before start date");
            case TRIP_NOT_FOUND -> error(HttpStatus.NOT_FOUND, "Trip not found");
            case TRIP_FORBIDDEN -> error(HttpStatus.FORBIDDEN, "You do not own this trip");
        };
    }

    @ExceptionHandler(ItineraryException.class)
    public ResponseEntity<ErrorResponse> itinerary(ItineraryException exception) {
        return switch (exception.reason()) {
            case INVALID_PERIOD -> error(HttpStatus.BAD_REQUEST, "End date cannot be before start date");
            case PERIOD_OUTSIDE_TRIP -> error(HttpStatus.CONFLICT, "Itinerary period must be inside the trip period");
            case CONFIRMATION_REQUIRED -> error(HttpStatus.BAD_REQUEST, "Itinerary deletion requires explicit confirmation");
            case ITINERARY_NOT_FOUND -> error(HttpStatus.NOT_FOUND, "Itinerary not found");
            case DESTINATION_NOT_FOUND -> error(HttpStatus.NOT_FOUND, "Destination not found");
        };
    }

    @ExceptionHandler(DailyItineraryException.class)
    public ResponseEntity<?> dailyItinerary(DailyItineraryException exception) {
        return switch (exception.reason()) {
            case INVALID_REQUEST -> error(HttpStatus.BAD_REQUEST, exception.getMessage());
            case RESOURCE_NOT_FOUND -> error(HttpStatus.NOT_FOUND, exception.getMessage());
            case STALE_REVISION, WARNINGS -> ResponseEntity.status(HttpStatus.CONFLICT).body(
                    new DailyItineraryConflictResponse(409, exception.getMessage(), exception.revision(),
                            exception.confirmation(), exception.warnings()));
        };
    }

    @ExceptionHandler(ItineraryReplacementException.class)
    public ResponseEntity<ReplacementConflict> itineraryReplacement(ItineraryReplacementException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ReplacementConflict(
                409, exception.getMessage(), exception.revision(), exception.dates()));
    }

    @ExceptionHandler(PlannedDatesConflictException.class)
    public ResponseEntity<PlannedDatesConflictException.Response> plannedDatesConflict(PlannedDatesConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(
                new PlannedDatesConflictException.Response(409, exception.getMessage(), exception.dates()));
    }

    @ExceptionHandler(TripPeriodConflictException.class)
    public ResponseEntity<ufcg.software.engineering.trip.share.dto.PeriodConflictResponse> periodConflict(TripPeriodConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ufcg.software.engineering.trip.share.dto.PeriodConflictResponse(
                        HttpStatus.CONFLICT.value(),
                        exception.getMessage(),
                        exception.getConflicts()
                ));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorResponse> invalidRequest(Exception exception) {
        return error(HttpStatus.BAD_REQUEST, "Invalid request body");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> integrity(DataIntegrityViolationException exception) {
        String periodConflict = knownPeriodConflict(exception);
        if (periodConflict != null) {
            return error(HttpStatus.CONFLICT, periodConflict);
        }
        // Only expected uniqueness races are client conflicts. Other database failures stay server errors.
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                    && java.util.Set.of("uq_auth_uuid", "uq_users_auth", "uq_users_email", "uq_users_username")
                    .contains(violation.getConstraintName() == null ? "" : violation.getConstraintName())) {
                return error(HttpStatus.CONFLICT, "UID, email or username already registered");
            }
            cause = cause.getCause();
        }
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Database operation failed");
    }

    private ResponseEntity<ErrorResponse> error(HttpStatus status, String message) {
        var response = ResponseEntity.status(status);
        if (status == HttpStatus.UNAUTHORIZED) response.header("WWW-Authenticate", "Bearer");
        return response.body(new ErrorResponse(status.value(), message));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ErrorResponse> databaseUnavailable(DataAccessException exception) {
        String periodConflict = knownPeriodConflict(exception);
        if (periodConflict != null) {
            return error(HttpStatus.CONFLICT, periodConflict);
        }
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Database operation unavailable");
    }

    private static String knownPeriodConflict(Throwable exception) {
        Set<String> messages = Set.of(
                "Itinerary period must be inside the trip period",
                "Remove itinerary days outside the new trip period first",
                "Adjust itineraries outside the new trip period first");
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException && "23514".equals(sqlException.getSQLState())
                    && sqlException.getMessage() != null) {
                for (String message : messages) {
                    if (sqlException.getMessage().lines()
                            .anyMatch(line -> line.equals(message) || line.equals("ERROR: " + message))) {
                        return message;
                    }
                }
            }
        }
        return null;
    }
}
