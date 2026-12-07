package com.flyscanner.affiliate.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

public record OfferAffiliateContext(String offerToken, String providerCode, Instant expiresAt,
                                    String origin, String destination, LocalDate departureDate,
                                    String carrierCode, int adults, int infants, String cabinClass) {
    public Map<String, String> searchCriteria() {
        return Map.of("origin", origin, "destination", destination,
                "departureDate", departureDate.toString(), "adults", String.valueOf(adults),
                "infants", String.valueOf(infants), "cabinClass", cabinClass);
    }
}
