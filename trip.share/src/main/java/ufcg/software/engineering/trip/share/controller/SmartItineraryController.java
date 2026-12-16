package ufcg.software.engineering.trip.share.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ufcg.software.engineering.trip.share.dto.GenerateItineraryRequest;
import ufcg.software.engineering.trip.share.dto.GenerateItineraryResponse;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.SmartItineraryService;

@RestController
@RequestMapping("/trips/{id}")
public class SmartItineraryController {
    private final SmartItineraryService service;

    public SmartItineraryController(SmartItineraryService service) {
        this.service = service;
    }

    @PostMapping("/days/{dayId}/generate")
    public GenerateItineraryResponse generateDay(@PathVariable UUID id, @PathVariable UUID dayId,
                                                 @Valid @RequestBody GenerateItineraryRequest request,
                                                 @AuthenticationPrincipal AuthenticatedUser identity) {
        return service.generate(id, dayId, request, identity);
    }

    @PostMapping("/generate")
    public GenerateItineraryResponse generateTrip(@PathVariable UUID id,
                                                  @Valid @RequestBody GenerateItineraryRequest request,
                                                  @AuthenticationPrincipal AuthenticatedUser identity) {
        return service.generate(id, null, request, identity);
    }
}
