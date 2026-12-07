package com.flyscanner.affiliate.persistence;

import com.flyscanner.affiliate.application.OfferAffiliateContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class OfferAffiliateContextRepository {
    private final JdbcTemplate jdbc;
    public OfferAffiliateContextRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<OfferAffiliateContext> find(String token) {
        return jdbc.query("""
                SELECT o.offer_token, o.provider_code, o.expires_at, s.adult_count, s.infant_count,
                       s.cabin_class, j.origin, j.destination, j.departure_date,
                       return_leg.departure_date AS return_date, fs.carrier_code
                FROM search.flight_offers o
                JOIN search.flight_searches s ON s.id = o.search_id
                JOIN search.flight_journeys j ON j.offer_token = o.offer_token AND j.leg_number = 1
                JOIN search.flight_segments fs ON fs.offer_token = j.offer_token
                     AND fs.leg_number = j.leg_number AND fs.segment_number = 1
                LEFT JOIN search.flight_journeys return_leg
                     ON return_leg.offer_token = o.offer_token AND return_leg.leg_number = 2
                WHERE o.offer_token = ?
                """, rs -> rs.next() ? Optional.of(new OfferAffiliateContext(
                rs.getString("offer_token"), rs.getString("provider_code"),
                rs.getTimestamp("expires_at").toInstant(), rs.getString("origin"),
                rs.getString("destination"), rs.getDate("departure_date").toLocalDate(),
                rs.getDate("return_date") == null ? null : rs.getDate("return_date").toLocalDate(),
                rs.getString("carrier_code"), rs.getInt("adult_count"),
                jdbc.query("SELECT age_years FROM search.search_children WHERE search_id = (SELECT search_id FROM search.flight_offers WHERE offer_token = ?) ORDER BY child_number",
                        (childRs, childRow) -> childRs.getInt(1), token),
                rs.getInt("infant_count"), rs.getString("cabin_class"))) : Optional.empty(), token);
    }
}
