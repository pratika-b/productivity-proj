package com.athena.eoffice.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Springdoc / OpenAPI 3 configuration.
 *
 * Swagger UI: GET /api/swagger-ui.html
 * Raw spec:   GET /api/v3/api-docs
 *
 * Bearer auth is registered so Swagger UI shows an "Authorize" button
 * where you can paste your JWT access token to test protected endpoints.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_AUTH = "bearerAuth";

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    @Bean
    public OpenAPI athenaOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Athena — e-Office Productivity Platform API")
                        .description("""
                                REST API for the **Athena e-Office Productivity & Employee Engagement Platform**.
                                
                                ### Authentication
                                1. `POST /api/auth/login` with `{"email":"...","password":"..."}`
                                2. Copy the `accessToken` from the response.
                                3. Click **Authorize** below and enter: `Bearer <your_token>`
                                
                                **Dev seed credentials** (password: `Admin@123`):
                                - `admin@athena.dev` — ADMIN
                                - `depthead@athena.dev` — DEPARTMENT_HEAD
                                - `teamhead@athena.dev` — TEAM_HEAD
                                - `employee@athena.dev` — EMPLOYEE
                                """)
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("Athena Dev Team")
                                .email("dev@athena.internal"))
                        .license(new License()
                                .name("Internal Use Only")))
                .servers(List.of(
                        new Server()
                                .url(baseUrl + "/api")
                                .description("Current server")))
                // Register Bearer JWT security scheme globally
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .name(BEARER_AUTH)
                                .description("Paste your access token here (without 'Bearer ' prefix)")))
                // Apply globally — individual endpoints can override with @SecurityRequirement
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
