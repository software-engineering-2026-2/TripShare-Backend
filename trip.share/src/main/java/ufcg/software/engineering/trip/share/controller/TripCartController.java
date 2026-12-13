package ufcg.software.engineering.trip.share.controller;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ufcg.software.engineering.trip.share.dto.AddCartItemRequest;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionResponse;
import ufcg.software.engineering.trip.share.dto.CartItemResponse;
import ufcg.software.engineering.trip.share.dto.CartItemTimeConstraintResponse;
import ufcg.software.engineering.trip.share.dto.TripCartResponse;
import ufcg.software.engineering.trip.share.dto.UpdateCartItemRequest;
import ufcg.software.engineering.trip.share.dto.UpdateCartItemTimeConstraintRequest;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.TripCartService;

@RestController
@RequestMapping("/trips/{id}/cart-items")
public class TripCartController {
    private final TripCartService service;

    public TripCartController(TripCartService service) {
        this.service = service;
    }

    @GetMapping
    public TripCartResponse list(@PathVariable UUID id, @AuthenticationPrincipal AuthenticatedUser identity) {
        return service.list(id, identity);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CartItemAdditionResponse add(@PathVariable UUID id, @RequestBody AddCartItemRequest request,
                                        @AuthenticationPrincipal AuthenticatedUser identity) {
        return service.add(id, request, identity);
    }

    @PatchMapping("/{itemId}")
    public CartItemResponse update(@PathVariable UUID id, @PathVariable UUID itemId,
                                   @RequestBody UpdateCartItemRequest request,
                                   @AuthenticationPrincipal AuthenticatedUser identity) {
        return service.update(id, itemId, request, identity);
    }

    @DeleteMapping("/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @PathVariable UUID itemId,
                       @AuthenticationPrincipal AuthenticatedUser identity) {
        service.delete(id, itemId, identity);
    }

    @PutMapping("/{itemId}/time-constraint")
    public CartItemTimeConstraintResponse updateTimeConstraint(@PathVariable UUID id, @PathVariable UUID itemId,
                                                               @RequestBody UpdateCartItemTimeConstraintRequest request,
                                                               @AuthenticationPrincipal AuthenticatedUser identity) {
        return service.updateTimeConstraint(id, itemId, request, identity);
    }
}
