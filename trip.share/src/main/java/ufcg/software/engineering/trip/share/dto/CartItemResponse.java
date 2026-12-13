package ufcg.software.engineering.trip.share.dto;

import ufcg.software.engineering.trip.share.dto.CartItemAdditionResponse.CartEntry;

public record CartItemResponse(CartEntry cartItem, long unallocatedCount) {}
