package ufcg.software.engineering.trip.share.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ufcg.software.engineering.trip.share.dto.PlaceDetailResponse;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.PlaceDetailService;

@RestController
@RequestMapping("/places")
public class PlaceController {
    private final PlaceDetailService places;

    public PlaceController(PlaceDetailService places) {
        this.places = places;
    }

    @GetMapping("/{placeId}")
    public PlaceDetailResponse getPlace(@PathVariable String placeId, @AuthenticationPrincipal AuthenticatedUser identity) {
        return places.getPlace(placeId, identity);
    }

    @GetMapping("/external/{source}/{externalId}")
    public PlaceDetailResponse getExternalPlace(@PathVariable String source, @PathVariable String externalId,
                                                @AuthenticationPrincipal AuthenticatedUser identity) {
        return places.getExternalPlace(source, externalId, identity);
    }
}
