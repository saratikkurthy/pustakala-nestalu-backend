package com.sarat.bookrequest.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenApiConfigTest {

    @Test
    void openApi_hasTitleAndJwtBearerScheme() {
        OpenAPI api = new OpenApiConfig().pustakalaOpenApi();

        assertEquals("Pustakala Nestalu API", api.getInfo().getTitle());
        SecurityScheme scheme = api.getComponents().getSecuritySchemes().get("bearerAuth");
        assertNotNull(scheme);
        assertEquals(SecurityScheme.Type.HTTP, scheme.getType());
        assertEquals("bearer", scheme.getScheme());
        assertEquals("JWT", scheme.getBearerFormat());
        assertTrue(api.getSecurity().stream()
                .anyMatch(req -> req.containsKey("bearerAuth")));
    }
}
