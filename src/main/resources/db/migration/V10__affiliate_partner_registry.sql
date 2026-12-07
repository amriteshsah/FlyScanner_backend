-- Phase 1 affiliate destinations: approved airline and OTA partners only.
-- Redirect URLs are generated server-side from this registry; clients never submit URLs.

CREATE TABLE affiliate.partners (
    partner_code VARCHAR(40) PRIMARY KEY,
    display_name VARCHAR(120) NOT NULL,
    partner_type VARCHAR(12) NOT NULL,
    website_host VARCHAR(255) NOT NULL,
    search_path VARCHAR(500) NOT NULL,
    affiliate_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    link_provider VARCHAR(20) NOT NULL DEFAULT 'DIRECT',
    carrier_code VARCHAR(8),
    affiliate_parameter_name VARCHAR(80),
    affiliate_marker VARCHAR(120),
    active BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_affiliate_partner_type CHECK (partner_type IN ('AIRLINE', 'OTA')),
    CONSTRAINT ck_affiliate_link_provider CHECK (link_provider IN ('DIRECT', 'TRAVELPAYOUTS')),
    CONSTRAINT ck_affiliate_partner_host CHECK (
        website_host = LOWER(website_host)
        AND website_host NOT LIKE '%/%'
        AND website_host NOT LIKE '%:%'
    )
);

ALTER TABLE affiliate.click_tracking ADD COLUMN partner_code VARCHAR(40);
ALTER TABLE affiliate.click_tracking ADD COLUMN click_token VARCHAR(64);
ALTER TABLE affiliate.click_tracking ADD COLUMN destination_url VARCHAR(2048);
ALTER TABLE affiliate.click_tracking ADD COLUMN click_expires_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE affiliate.click_tracking ADD COLUMN consumed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE affiliate.click_tracking ADD COLUMN link_type VARCHAR(20) NOT NULL DEFAULT 'SEARCH_PAGE';
ALTER TABLE affiliate.click_tracking ADD CONSTRAINT fk_affiliate_click_partner
    FOREIGN KEY (partner_code) REFERENCES affiliate.partners (partner_code);
ALTER TABLE affiliate.click_tracking ADD CONSTRAINT uq_affiliate_click_token UNIQUE (click_token);
ALTER TABLE affiliate.click_tracking ADD CONSTRAINT ck_affiliate_click_link_type
    CHECK (link_type IN ('SEARCH_PAGE', 'AFFILIATE_DEEP_LINK'));

CREATE INDEX idx_affiliate_click_offer_clicked
    ON affiliate.click_tracking (offer_token, clicked_at);
CREATE INDEX idx_affiliate_partners_active
    ON affiliate.partners (partner_type, active, affiliate_enabled);

-- Deliberately do not seed real partner domains or affiliate credentials here.
-- Activate a partner only after its program terms, deep-link format and tracking
-- permissions have been reviewed and configured for FlyScanner.
