package com.flyscanner.affiliate.persistence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AffiliateClickRepository {
    private final JdbcTemplate jdbc;

    public AffiliateClickRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void save(UUID id, String offerToken, String providerCode, String partnerCode,
                     String clickToken, String affiliateSubId, String destination, String linkType,
                     Instant clickedAt, Instant expiresAt) {
        jdbc.update("""
                INSERT INTO affiliate.click_tracking
                  (id, offer_token, provider_code, affiliate_sub_id, clicked_at,
                   partner_code, click_token, destination_url, click_expires_at, link_type)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, offerToken, providerCode, affiliateSubId, Timestamp.from(clickedAt),
                partnerCode, clickToken, destination, Timestamp.from(expiresAt), linkType);
    }

    public Optional<String> consumeDestination(String clickToken, Instant now) {
        int updated = jdbc.update("""
                UPDATE affiliate.click_tracking
                   SET consumed_at = ?
                 WHERE click_token = ?
                   AND consumed_at IS NULL
                   AND click_expires_at > ?
                """, Timestamp.from(now), clickToken, Timestamp.from(now));
        if (updated != 1) return Optional.empty();
        return jdbc.query("""
                SELECT destination_url FROM affiliate.click_tracking WHERE click_token = ?
                """, rs -> rs.next() ? Optional.ofNullable(rs.getString(1)) : Optional.empty(), clickToken);
    }
}
