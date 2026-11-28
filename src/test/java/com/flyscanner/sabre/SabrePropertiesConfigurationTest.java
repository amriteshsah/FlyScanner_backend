package com.flyscanner.sabre;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "SABRE_ENABLED=true",
        "SABRE_USERNAME=test-epr",
        "SABRE_GROUP=test-pcc",
        "SABRE_DOMAIN=AA",
        "SABRE_PASSWORD=test-password"
})
@ActiveProfiles("local")
class SabrePropertiesConfigurationTest {

    @Autowired
    private SabreProperties properties;

    @Test
    void bindsSabreCredentialsWithoutRequiringTheSabreProfile() {
        assertTrue(properties.isEnabled());
        assertEquals("test-epr", properties.getUsername());
        assertEquals("test-pcc", properties.getGroup());
        assertEquals("AA", properties.getDomain());
        assertEquals("test-password", properties.getPassword());
    }
}
