package ufcg.software.engineering.trip.share.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ufcg.software.engineering.trip.share.dto.ExploreCardResponse;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.ExploreService;

@RestController
@RequestMapping("/trips/{id}/explore")
public class ExploreController {
    private final ExploreService exploreService;

    public ExploreController(ExploreService exploreService) {
        this.exploreService = exploreService;
    }

    @GetMapping
    public List<ExploreCardResponse> getTripExplore(
            @PathVariable UUID id,
            @RequestParam(required = false) UUID itineraryId,
            @RequestParam(required = false) String category,
            @AuthenticationPrincipal AuthenticatedUser identity) {
        return exploreService.getTripExplore(id, itineraryId, category, identity);
    }
}
