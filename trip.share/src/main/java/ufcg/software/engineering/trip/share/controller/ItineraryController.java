package ufcg.software.engineering.trip.share.controller;

import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ufcg.software.engineering.trip.share.dto.*;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.ItineraryService;

@RestController
@RequestMapping("/trips/{id}/itineraries")
public class ItineraryController {
    private final ItineraryService itineraryService;

    public ItineraryController(ItineraryService itineraryService) {
        this.itineraryService = itineraryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ItineraryResponse createItinerary(@PathVariable UUID id,
                                             @AuthenticationPrincipal AuthenticatedUser identity,
                                             @Valid @RequestBody CreateItineraryRequest request) {
        return itineraryService.createItinerary(id, request, identity);
    }

    @GetMapping
    public ItinerariesResponse getItineraries(@PathVariable UUID id,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size,
                                             @AuthenticationPrincipal AuthenticatedUser identity) {
        return itineraryService.getItineraries(id, identity, page, size);
    }

    @GetMapping("/{itineraryId}")
    public ItineraryResponse getItinerary(@PathVariable UUID id, @PathVariable UUID itineraryId,
                                          @AuthenticationPrincipal AuthenticatedUser identity) {
        return itineraryService.getItinerary(id, itineraryId, identity);
    }

    @PatchMapping("/{itineraryId}")
    public ItineraryResponse updateItinerary(@PathVariable UUID id, @PathVariable UUID itineraryId,
                                             @AuthenticationPrincipal AuthenticatedUser identity,
                                             @Valid @RequestBody UpdateItineraryRequest request) {
        return itineraryService.updateItinerary(id, itineraryId, request, identity);
    }

    @DeleteMapping("/{itineraryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItinerary(@PathVariable UUID id, @PathVariable UUID itineraryId,
                                @RequestParam(required = false) String confirm,
                                @AuthenticationPrincipal AuthenticatedUser identity) {
        itineraryService.deleteItinerary(id, itineraryId, identity, "true".equals(confirm));
    }
}
