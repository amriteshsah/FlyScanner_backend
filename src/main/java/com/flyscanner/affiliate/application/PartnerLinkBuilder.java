package com.flyscanner.affiliate.application;

import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class PartnerLinkBuilder {
    private static final Pattern HOST = Pattern.compile("^[a-z0-9.-]+$");
    private static final Set<String> RESERVED = Set.of("localhost", "127.0.0.1");

    public URI buildSearchUri(AffiliatePartner partner, Map<String, String> criteria) {
        String host = partner.websiteHost();
        String path = partner.searchPath();
        if (host == null || !host.equals(host.toLowerCase()) || !HOST.matcher(host).matches()
                || host.contains("..") || RESERVED.contains(host) || host.startsWith(".") || host.endsWith(".")) {
            throw new IllegalArgumentException("Partner host is not an approved hostname.");
        }
        if (path == null || !path.startsWith("/") || path.startsWith("//")
                || path.contains("..") || path.contains("\\") || path.contains("?") || path.contains("#")) {
            throw new IllegalArgumentException("Partner search path must be a fixed absolute path.");
        }
        UriComponentsBuilder builder = UriComponentsBuilder.newInstance()
                .scheme("https").host(host).path(path);
        criteria.forEach((key, value) -> {
            if (value != null && !value.isBlank()) builder.queryParam(key, value);
        });
        return builder.build().encode().toUri();
    }
}
