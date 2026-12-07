package com.flyscanner.affiliate.application;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TravelpayoutsLinkClientTest {
    @Test
    void requiresTokenProjectAndMarkerBeforeCallingAffiliateApi() {
        var client = new TravelpayoutsLinkClient(RestClient.builder(),
                "https://api.travelpayouts.com", "", 0, 0);
        assertFalse(client.isConfigured());

        var configured = new TravelpayoutsLinkClient(RestClient.builder(),
                "https://api.travelpayouts.com", "token", 123, 456);
        assertTrue(configured.isConfigured());
    }
}
