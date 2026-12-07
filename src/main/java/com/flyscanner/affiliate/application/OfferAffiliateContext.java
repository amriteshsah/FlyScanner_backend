package com.flyscanner.affiliate.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

public record OfferAffiliateContext(String offerToken, String providerCode, Instant expiresAt,
                                    String origin, String destination, LocalDate departureDate,
                                    LocalDate returnDate, String carrierCode, int adults,
                                    List<Integer> childrenAges, int infants, String cabinClass) {
    public Map<String, String> searchCriteria() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("origin", origin);
        values.put("destination", destination);
        values.put("departureDate", departureDate.toString());
        if (returnDate != null) values.put("returnDate", returnDate.toString());
        values.put("adults", String.valueOf(adults));
        if (!childrenAges.isEmpty()) {
            values.put("children", String.valueOf(childrenAges.size()));
            values.put("childrenAges", childrenAges.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(",")));
        }
        values.put("infants", String.valueOf(infants));
        values.put("cabinClass", cabinClass);
        return values;
    }
}
