package com.researchos.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
  @Bean
  OpenAPI researchOsOpenApi() {
    String bearer = "bearerAuth";
    return new OpenAPI()
        .info(new Info()
            .title("Research OS API")
            .version("1.0.0")
            .description("Production REST API for Research OS academic research, knowledge base, AI tools, planner, and profile workflows."))
        .components(new Components().addSecuritySchemes(bearer, new SecurityScheme()
            .name(bearer)
            .type(SecurityScheme.Type.HTTP)
            .scheme("bearer")
            .bearerFormat("JWT")))
        .addSecurityItem(new SecurityRequirement().addList(bearer));
  }
}
