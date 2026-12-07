package com.flyscanner.search.application;

import com.flyscanner.search.api.dto.FlightOfferResponse;
import com.flyscanner.search.persistence.FlightOfferLookupRepository;
import org.springframework.stereotype.Service;

@Service
public class FlightOfferLookupService {
    private final FlightOfferLookupRepository repository;
    public FlightOfferLookupService(FlightOfferLookupRepository repository) { this.repository = repository; }

    public FlightOfferResponse get(String offerToken) {
        return repository.find(offerToken)
                .orElseThrow(() -> new IllegalArgumentException("Flight offer was not found."));
    }
}
