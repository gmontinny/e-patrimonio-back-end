package br.com.gmontinny.infrastructure.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("e-Patrimônio API")
                        .description("Sistema de controle patrimonial — Spring Boot 4.x + Java 25 + DDD + HATEOAS nível 3")
                        .version("1.0.0"))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Access Token JWT (15 min). Obtenha via POST /api/v1/auth/login")));
    }

    @Bean
    public GroupedOpenApi authGroup() {
        return GroupedOpenApi.builder()
                .group("1-autenticacao")
                .displayName("Autenticação")
                .pathsToMatch("/api/v1/auth/**")
                .build();
    }

    @Bean
    public GroupedOpenApi identityGroup() {
        return GroupedOpenApi.builder()
                .group("2-identidade")
                .displayName("Contas e Identidade")
                .pathsToMatch("/api/v1/accounts/**", "/api/v1/roles/**", "/api/v1/recursos/**")
                .build();
    }

    @Bean
    public GroupedOpenApi catalogoGroup() {
        return GroupedOpenApi.builder()
                .group("3-catalogo")
                .displayName("Catálogo")
                .pathsToMatch("/api/v1/catalogo/**")
                .build();
    }

    @Bean
    public GroupedOpenApi patrimonioGroup() {
        return GroupedOpenApi.builder()
                .group("4-patrimonio")
                .displayName("Patrimônio")
                .pathsToMatch("/api/v1/patrimonio/**")
                .build();
    }

    @Bean
    public GroupedOpenApi integracaoTceGroup() {
        return GroupedOpenApi.builder()
                .group("5-integracao-tce")
                .displayName("Integração TCE")
                .pathsToMatch("/api/v1/integracao/tce/**")
                .build();
    }
}