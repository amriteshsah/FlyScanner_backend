package com.flyscanner.affiliate.persistence;

import com.flyscanner.affiliate.api.PartnerType;
import com.flyscanner.affiliate.application.AffiliatePartner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class AffiliatePartnerRepository {
    private static final String COLUMNS = """
            partner_code, display_name, partner_type, website_host, search_path,
            affiliate_enabled, link_provider, carrier_code, affiliate_parameter_name, affiliate_marker
            """;
    private final JdbcTemplate jdbc;

    public AffiliatePartnerRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<AffiliatePartner> findEligible(String carrierCode) {
        return jdbc.query("""
                SELECT %s
                FROM affiliate.partners
                WHERE active = TRUE
                  AND (partner_type = 'OTA' OR (partner_type = 'AIRLINE' AND carrier_code = ?))
                ORDER BY CASE partner_type WHEN 'AIRLINE' THEN 0 ELSE 1 END, display_name
                """.formatted(COLUMNS), (rs, row) -> mapPartner(rs), carrierCode);
    }

    public AffiliatePartner findActive(String partnerCode) {
        return jdbc.query("""
                SELECT %s FROM affiliate.partners
                WHERE partner_code = ? AND active = TRUE
                """.formatted(COLUMNS), (rs, row) -> mapPartner(rs), partnerCode)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Partner is not active."));
    }

    private AffiliatePartner mapPartner(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new AffiliatePartner(
                rs.getString("partner_code"), rs.getString("display_name"),
                PartnerType.valueOf(rs.getString("partner_type")), rs.getString("website_host"),
                rs.getString("search_path"), rs.getBoolean("affiliate_enabled"),
                rs.getString("link_provider"), rs.getString("carrier_code"),
                rs.getString("affiliate_parameter_name"), rs.getString("affiliate_marker"));
    }
}
