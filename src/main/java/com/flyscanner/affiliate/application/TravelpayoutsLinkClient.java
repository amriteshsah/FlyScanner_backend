package com.flyscanner.affiliate.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
public class TravelpayoutsLinkClient {
    private static final Logger log = LoggerFactory.getLogger(TravelpayoutsLinkClient.class);
    private final RestClient client;
    private final String apiToken;
    private final Integer trs;
    private final Integer marker;

    public TravelpayoutsLinkClient(
            RestClient.Builder builder,
            @Value("${flyscanner.affiliate.travelpayouts.base-url:https://api.travelpayouts.com}") String baseUrl,
            @Value("${flyscanner.affiliate.travelpayouts.api-token:}") String apiToken,
            @Value("${flyscanner.affiliate.travelpayouts.trs:0}") Integer trs,
            @Value("${flyscanner.affiliate.travelpayouts.marker:0}") Integer marker) {
        this.client = builder.baseUrl(baseUrl).build();
        this.apiToken = apiToken;
        this.trs = trs;
        this.marker = marker;
    }

    public boolean isConfigured() {
        return apiToken != null && !apiToken.isBlank() && trs != null && trs > 0
                && marker != null && marker > 0;
    }

    public String createAffiliateLink(String destinationUrl, String subId) {
        if (!isConfigured()) {
            throw new IllegalStateException("Travelpayouts link generation is not configured.");
        }
        TravelpayoutsRequest request = new TravelpayoutsRequest(
                trs, marker, false, List.of(new TravelpayoutsInputLink(destinationUrl, subId)));
        TravelpayoutsResponse response = client.post()
                .uri("/links/v1/create")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Access-Token", apiToken)
                .body(request)
                .retrieve()
                .body(TravelpayoutsResponse.class);
        if (response == null || response.result() == null || response.result().links() == null
                || response.result().links().isEmpty()) {
            throw new IllegalStateException("Travelpayouts did not return an affiliate link.");
        }
        TravelpayoutsOutputLink link = response.result().links().getFirst();
        if (!"success".equalsIgnoreCase(link.code()) || link.partnerUrl() == null
                || link.partnerUrl().isBlank()) {
            throw new IllegalStateException("Travelpayouts could not generate an affiliate link for this brand.");
        }
        return link.partnerUrl();
    }

    private record TravelpayoutsRequest(Integer trs, Integer marker, boolean shorten,
                                        List<TravelpayoutsInputLink> links) {}
    private record TravelpayoutsInputLink(String url, String sub_id) {}
    private record TravelpayoutsResponse(TravelpayoutsResult result, String code, Integer status) {}
    private record TravelpayoutsResult(Integer trs, Integer marker, Boolean shorten,
                                       List<TravelpayoutsOutputLink> links) {}
    private record TravelpayoutsOutputLink(String url, String code,
                                           @com.fasterxml.jackson.annotation.JsonProperty("partner_url") String partnerUrl) {}
}
