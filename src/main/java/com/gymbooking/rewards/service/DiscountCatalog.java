package com.gymbooking.rewards.service;

import com.gymbooking.common.exception.RequestValidationException;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DiscountCatalog {
    private static final List<Offer> OFFERS = List.of(
            new Offer(10, 5), new Offer(25, 11), new Offer(50, 20),
            new Offer(75, 27), new Offer(100, 35));

    public List<Offer> offers() { return OFFERS; }

    public int price(Integer percent) {
        return OFFERS.stream().filter(offer -> Integer.valueOf(offer.percent()).equals(percent))
                .findFirst().orElseThrow(() -> new RequestValidationException("percent",
                        "must be one of 10, 25, 50, 75, 100")).priceStars();
    }

    public record Offer(int percent, int priceStars) {}
}
