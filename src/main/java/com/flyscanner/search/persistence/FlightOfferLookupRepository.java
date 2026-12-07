package com.flyscanner.search.persistence;

import com.flyscanner.search.api.dto.FlightOfferResponse;
import com.flyscanner.search.domain.FlightJourney;
import com.flyscanner.search.domain.FlightSegment;
import com.flyscanner.search.domain.Money;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class FlightOfferLookupRepository {
    private final JdbcTemplate jdbc;

    public FlightOfferLookupRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<FlightOfferResponse> find(String offerToken) {
        List<OfferRow> rows = jdbc.query("""
                SELECT offer_token, provider_code, price_amount, price_currency, stop_count,
                       total_duration_minutes, checked_at, expires_at, affiliate_redirect_available
                FROM search.flight_offers WHERE offer_token = ?
                """, (rs, row) -> new OfferRow(
                rs.getString("offer_token"), rs.getString("provider_code"),
                rs.getBigDecimal("price_amount"), rs.getString("price_currency"),
                rs.getInt("stop_count"), rs.getInt("total_duration_minutes"),
                rs.getTimestamp("checked_at").toInstant(), rs.getTimestamp("expires_at").toInstant(),
                rs.getBoolean("affiliate_redirect_available")), offerToken);
        if (rows.isEmpty()) return Optional.empty();
        OfferRow offer = rows.getFirst();
        List<JourneyRow> journeyRows = jdbc.query("""
                SELECT leg_number, origin, destination, departure_date, duration_minutes, stop_count
                FROM search.flight_journeys WHERE offer_token = ? ORDER BY leg_number
                """, (rs, row) -> new JourneyRow(
                rs.getInt("leg_number"), rs.getString("origin"), rs.getString("destination"),
                rs.getDate("departure_date").toLocalDate(), rs.getInt("duration_minutes"),
                rs.getInt("stop_count")), offerToken);

        List<FlightJourney> journeys = new ArrayList<>();
        for (JourneyRow journey : journeyRows) {
            List<FlightSegment> segments = jdbc.query("""
                    SELECT origin, destination, carrier_code, flight_number, departure_at, arrival_at, duration_minutes
                    FROM search.flight_segments WHERE offer_token = ? AND leg_number = ? ORDER BY segment_number
                    """, (rs, row) -> new FlightSegment(
                    rs.getString("origin"), rs.getString("destination"), rs.getString("carrier_code"),
                    rs.getString("flight_number"), rs.getTimestamp("departure_at").toInstant(),
                    rs.getTimestamp("arrival_at").toInstant(), rs.getInt("duration_minutes")),
                    offerToken, journey.legNumber());
            journeys.add(new FlightJourney(journey.legNumber(), journey.origin(), journey.destination(),
                    journey.departureDate(), segments, journey.durationMinutes(), journey.stopCount()));
        }
        return Optional.of(new FlightOfferResponse(offer.token(), offer.provider(),
                new Money(offer.amount(), offer.currency()), journeys, offer.stops(),
                offer.duration(), offer.checkedAt(), offer.expiresAt(), offer.redirectAvailable()));
    }

    private record OfferRow(String token, String provider, BigDecimal amount, String currency,
                            int stops, int duration, java.time.Instant checkedAt,
                            java.time.Instant expiresAt, boolean redirectAvailable) {}
    private record JourneyRow(int legNumber, String origin, String destination,
                              java.time.LocalDate departureDate, int durationMinutes, int stopCount) {}
}
