package com.sarat.bookrequest.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger UI configuration. Docs are served at /swagger-ui.html with the
 * raw OpenAPI JSON at /v3/api-docs. The JWT bearer scheme lets you click
 * "Authorize" in Swagger UI and paste the token returned by
 * POST /api/auth/login to try the secured endpoints.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI pustakalaOpenApi() {
        String schemeName = "bearerAuth";
        return new OpenAPI()
                .info(new Info()
                        .title("Pustakala Nestalu API")
                        .description("Book-request website API. Log in via POST /api/auth/login, "
                                + "then click Authorize and paste the JWT token to call secured endpoints.")
                        .version("1.0.0"))
                .components(new Components()
                        .addSecuritySchemes(schemeName, new SecurityScheme()
                                .name(schemeName)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(schemeName));
    }
}
