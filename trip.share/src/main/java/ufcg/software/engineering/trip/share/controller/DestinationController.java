package ufcg.software.engineering.trip.share.controller;

import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ufcg.software.engineering.trip.share.dto.CreateDestinationRequest;
import ufcg.software.engineering.trip.share.dto.DestinationOptionResponse;
import ufcg.software.engineering.trip.share.dto.DestinationResponse;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.DestinationService;

@RestController
@RequestMapping("/destinations")
public class DestinationController {
    private final DestinationService destinationService;

    public DestinationController(DestinationService destinationService) {
        this.destinationService = destinationService;
    }

    /** Parameters stay as text because the service checks the profile before validating them. */
    @GetMapping
    public List<DestinationOptionResponse> search(@RequestParam(required = false) String query,
                                                  @RequestParam(required = false) String country,
                                                  @RequestParam(required = false) String more,
                                                  @AuthenticationPrincipal AuthenticatedUser identity) {
        return destinationService.search(query, country, more, identity);
    }

    @PostMapping
    public DestinationResponse create(@RequestBody CreateDestinationRequest request,
                                      @AuthenticationPrincipal AuthenticatedUser identity) {
        return destinationService.create(request, identity);
    }
}
