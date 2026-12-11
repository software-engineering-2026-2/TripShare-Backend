package ufcg.software.engineering.trip.share.controller;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ufcg.software.engineering.trip.share.dto.AddCartItemRequest;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionResponse;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.TripCartService;

@RestController
@RequestMapping("/trips/{id}/cart-items")
public class TripCartController {
    private final TripCartService service;

    public TripCartController(TripCartService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CartItemAdditionResponse add(@PathVariable UUID id, @RequestBody AddCartItemRequest request,
                                        @AuthenticationPrincipal AuthenticatedUser identity) {
        return service.add(id, request, identity);
    }
}
