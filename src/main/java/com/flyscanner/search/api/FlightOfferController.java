package com.flyscanner.search.api;

import com.flyscanner.search.api.dto.FlightOfferResponse;
import com.flyscanner.search.application.FlightOfferLookupService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Flight offers", description = "Retrieve persisted flight offer snapshots")
@RequestMapping("/api/v1/offers")
public class FlightOfferController {
    private final FlightOfferLookupService service;
    public FlightOfferController(FlightOfferLookupService service) { this.service = service; }

    @GetMapping("/{offerToken}")
    public FlightOfferResponse get(@PathVariable String offerToken) {
        return service.get(offerToken);
    }
}
