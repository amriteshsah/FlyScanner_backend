package com.flyscanner.affiliate.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

public record OfferAffiliateContext(String offerToken, String providerCode, Instant expiresAt,
                                    String origin, String destination, LocalDate departureDate,
                                    LocalDate returnDate, String carrierCode, int adults,
                                    int infants, String cabinClass) {
    public Map<String, String> searchCriteria() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("origin", origin);
        values.put("destination", destination);
        values.put("departureDate", departureDate.toString());
        if (returnDate != null) values.put("returnDate", returnDate.toString());
        values.put("adults", String.valueOf(adults));
        values.put("infants", String.valueOf(infants));
        values.put("cabinClass", cabinClass);
        return values;
    }
}
