package ufcg.software.engineering.trip.share.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ufcg.software.engineering.trip.share.dto.DailyItineraryResponse;
import ufcg.software.engineering.trip.share.dto.SaveDailyItineraryRequest;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.DailyItineraryService;

@RestController
@RequestMapping("/trips/{id}/days")
public class DailyItineraryController {
    private final DailyItineraryService service;

    public DailyItineraryController(DailyItineraryService service) {
        this.service = service;
    }

    @GetMapping
    public DailyItineraryResponse.Days list(@PathVariable UUID id,
                                            @AuthenticationPrincipal AuthenticatedUser identity) {
        return service.list(id, identity);
    }

    @GetMapping("/{dayId}")
    public DailyItineraryResponse.Detail detail(@PathVariable UUID id, @PathVariable UUID dayId,
                                                 @AuthenticationPrincipal AuthenticatedUser identity) {
        return service.detail(id, dayId, identity);
    }

    @PutMapping
    public DailyItineraryResponse.Saved save(@PathVariable UUID id,
                                              @Valid @RequestBody SaveDailyItineraryRequest request,
                                              @AuthenticationPrincipal AuthenticatedUser identity) {
        return service.save(id, request, identity);
    }

    @DeleteMapping("/{dayId}/activities")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@PathVariable UUID id, @PathVariable UUID dayId,
                      @RequestParam(required = false) Long revision,
                      @RequestParam(required = false) String confirm,
                      @AuthenticationPrincipal AuthenticatedUser identity) {
        service.clear(id, dayId, revision, "true".equals(confirm), identity);
    }
}
