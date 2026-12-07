package com.flyscanner.affiliate.persistence;

import com.flyscanner.affiliate.application.OfferAffiliateContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class OfferAffiliateContextRepository {
    private final JdbcTemplate jdbc;
    public OfferAffiliateContextRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<OfferAffiliateContext> find(String token) {
        List<OfferRow> rows = jdbc.query("""
                SELECT o.offer_token, o.provider_code, o.expires_at, s.id AS search_id,
                       s.adult_count, s.infant_count, s.cabin_class, j.origin, j.destination,
                       j.departure_date, return_leg.departure_date AS return_date, fs.carrier_code
                FROM search.flight_offers o
                JOIN search.flight_searches s ON s.id = o.search_id
                JOIN search.flight_journeys j ON j.offer_token = o.offer_token AND j.leg_number = 1
                JOIN search.flight_segments fs ON fs.offer_token = j.offer_token
                     AND fs.leg_number = j.leg_number AND fs.segment_number = 1
                LEFT JOIN search.flight_journeys return_leg
                     ON return_leg.offer_token = o.offer_token AND return_leg.leg_number = 2
                WHERE o.offer_token = ?
                """, (rs, row) -> new OfferRow(
                rs.getString("offer_token"), rs.getString("provider_code"),
                rs.getTimestamp("expires_at").toInstant(), rs.getString("search_id"),
                rs.getString("origin"), rs.getString("destination"),
                rs.getDate("departure_date").toLocalDate(),
                rs.getDate("return_date") == null ? null : rs.getDate("return_date").toLocalDate(),
                rs.getString("carrier_code"), rs.getInt("adult_count"), rs.getInt("infant_count"),
                rs.getString("cabin_class")), token);
        if (rows.isEmpty()) return Optional.empty();
        OfferRow offer = rows.getFirst();
        List<Integer> childAges = jdbc.query("""
                SELECT age_years FROM search.search_children
                WHERE search_id = ? ORDER BY child_number
                """, (rs, row) -> rs.getInt(1), offer.searchId());
        return Optional.of(new OfferAffiliateContext(offer.token(), offer.provider(), offer.expiresAt(),
                offer.origin(), offer.destination(), offer.departureDate(), offer.returnDate(),
                offer.carrierCode(), offer.adults(), childAges, offer.infants(), offer.cabinClass()));
    }

    private record OfferRow(String token, String provider, java.time.Instant expiresAt, String searchId,
                            String origin, String destination, java.time.LocalDate departureDate,
                            java.time.LocalDate returnDate, String carrierCode, int adults,
                            int infants, String cabinClass) {}
}
