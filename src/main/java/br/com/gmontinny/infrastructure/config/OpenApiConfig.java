package br.com.gmontinny.infrastructure.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

@Configuration
public class OpenApiConfig {

    private static final String PROBLEM_DETAIL_REF = "#/components/schemas/ProblemDetail";

    private static final String API_DESCRIPTION = """
            API RESTful **Nível 3 (HATEOAS)** para gestão de patrimônio público municipal/estadual, \
            aderente às normas **NBC TSP 07**, **MCASP/PCASP** e prestação de contas plugável a Tribunais de Contas (**APLIC / TCE-MT** e padrão **NACIONAL_MCASP**).

            ### Como testar nesta tela
            1. Use o seletor **Select a definition** (topo direito) para ver **0. Todos os Endpoints** ou filtrar por módulo.
            2. Chame `POST /api/v1/auth/login` com CPF e senha válidos para obter o `accessToken` (válido por 15 min).
            3. Clique no botão **Authorize** (acima à direita) e informe apenas o valor do `accessToken` (o prefixo `Bearer` é adicionado automaticamente).

            ### Convenções da API
            - **Permissões granulares:** cada operação exige permissão no recurso correspondente (`consultar`, `inserir`, `alterar` ou `excluir`).
            - **Concorrência otimista (`version`):** operações de atualização (`PUT`/`PATCH`) e exclusão (`DELETE`) exigem a versão atual do registro. Se o registro foi alterado por outro usuário, a API retorna **`409 Conflict`**.
            - **HATEOAS (`_links`):** todas as respostas de leitura/criação retornam links navegáveis para os recursos relacionados.
            - **Erros padronizados (RFC 9457):** erros retornam `application/problem+json` (`ProblemDetail`) com `type`, `title`, `status`, `detail` e, quando aplicável, `campos` (validação `422`) ou `criticas` (pré-validação TCE).
            - **Rate Limit:** limite distribuído de **100 requisições/minuto por IP** via Redis (`429 Too Many Requests` + cabeçalho `Retry-After`).
            """;

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("e-Patrimônio API")
                        .description(API_DESCRIPTION)
                        .version("1.0.0"))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Access Token JWT (expira em 15 minutos). Obtenha via POST /api/v1/auth/login.")));
    }

    @Bean
    public GroupedOpenApi allGroup() {
        return GroupedOpenApi.builder()
                .group("0-todos")
                .displayName("0. Todos os Endpoints")
                .pathsToMatch("/api/v1/**")
                .addOpenApiCustomizer(globalResponsesCustomizer())
                .build();
    }

    @Bean
    public GroupedOpenApi authGroup() {
        return GroupedOpenApi.builder()
                .group("1-autenticacao")
                .displayName("1. Autenticação")
                .pathsToMatch("/api/v1/auth/**")
                .addOpenApiCustomizer(globalResponsesCustomizer())
                .build();
    }

    @Bean
    public GroupedOpenApi identityGroup() {
        return GroupedOpenApi.builder()
                .group("2-identidade")
                .displayName("2. Contas e Identidade")
                .pathsToMatch("/api/v1/accounts/**", "/api/v1/roles/**", "/api/v1/recursos/**")
                .addOpenApiCustomizer(globalResponsesCustomizer())
                .build();
    }

    @Bean
    public GroupedOpenApi catalogoGroup() {
        return GroupedOpenApi.builder()
                .group("3-catalogo")
                .displayName("3. Catálogo")
                .pathsToMatch("/api/v1/catalogo/**")
                .addOpenApiCustomizer(globalResponsesCustomizer())
                .build();
    }

    @Bean
    public GroupedOpenApi patrimonioGroup() {
        return GroupedOpenApi.builder()
                .group("4-patrimonio")
                .displayName("4. Patrimônio")
                .pathsToMatch("/api/v1/patrimonio/**")
                .addOpenApiCustomizer(globalResponsesCustomizer())
                .build();
    }

    @Bean
    public GroupedOpenApi integracaoTceGroup() {
        return GroupedOpenApi.builder()
                .group("5-integracao-tce")
                .displayName("5. Integração TCE")
                .pathsToMatch("/api/v1/integracao/tce/**")
                .addOpenApiCustomizer(globalResponsesCustomizer())
                .build();
    }

    @Bean
    public GroupedOpenApi relatoriosGroup() {
        return GroupedOpenApi.builder()
                .group("6-relatorios")
                .displayName("6. Relatórios Oficiais")
                .pathsToMatch("/api/v1/relatorios/**")
                .addOpenApiCustomizer(globalResponsesCustomizer())
                .build();
    }

    @Bean
    public GroupedOpenApi inteligenciaGroup() {
        return GroupedOpenApi.builder()
                .group("7-inteligencia")
                .displayName("7. Inteligência Patrimonial & IA")
                .pathsToMatch("/api/v1/inteligencia/**")
                .addOpenApiCustomizer(globalResponsesCustomizer())
                .build();
    }

    private OpenApiCustomizer globalResponsesCustomizer() {
        return openApi -> {
            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }
            openApi.getComponents().addSchemas("ProblemDetail", problemDetailSchema());

            if (openApi.getPaths() == null) {
                return;
            }
            openApi.getPaths().values().forEach(pathItem ->
                    pathItem.readOperations().forEach(this::enrichOperationResponses));
        };
    }

    private void enrichOperationResponses(Operation operation) {
        ApiResponses responses = operation.getResponses();
        if (responses == null) {
            return;
        }
        boolean isPublic = operation.getSecurity() != null && operation.getSecurity().isEmpty();
        if (!isPublic) {
            responses.computeIfAbsent("401", code -> problemResponse(
                    "Não autenticado — token JWT ausente, inválido, expirado ou revogado no logout."));
            responses.computeIfAbsent("403", code -> problemResponse(
                    "Acesso negado — usuário autenticado não possui permissão para esta operação."));
        }
        responses.computeIfAbsent("429", code -> new ApiResponse()
                .description("Limite de requisições excedido (100 req/min por IP).")
                .addHeaderObject("Retry-After", new Header()
                        .description("Tempo em segundos para aguardar antes de tentar novamente.")
                        .schema(new Schema<Integer>().type("integer").example(60))));
    }

    private ApiResponse problemResponse(String description) {
        return new ApiResponse()
                .description(description)
                .content(new Content().addMediaType("application/problem+json",
                        new MediaType().schema(new Schema<>().$ref(PROBLEM_DETAIL_REF))));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private Schema<?> problemDetailSchema() {
        Schema schema = new Schema<>();
        schema.setType("object");
        schema.setDescription("Formato padronizado de erro conforme RFC 9457 (Problem Details for HTTP APIs).");
        schema.setProperties(Map.of(
                "type", new Schema<String>().type("string")
                        .description("URI identificando o tipo semântico do erro.")
                        .example("https://epatrimonio.api/errors/dados-invalidos"),
                "title", new Schema<String>().type("string")
                        .description("Resumo curto e legível do erro.")
                        .example("Dados inválidos"),
                "status", new Schema<Integer>().type("integer")
                        .description("Código de status HTTP.")
                        .example(422),
                "detail", new Schema<String>().type("string")
                        .description("Explicação específica da ocorrência do erro.")
                        .example("Um ou mais campos estão inválidos."),
                "instance", new Schema<String>().type("string")
                        .description("Path da requisição que originou o erro.")
                        .example("/api/v1/patrimonio/bens"),
                "campos", new Schema<List<String>>().type("array")
                        .items(new Schema<String>().type("string"))
                        .description("Lista de erros por campo (presente em falhas de Bean Validation — 422)."),
                "criticas", new Schema<List<String>>().type("array")
                        .items(new Schema<String>().type("string"))
                        .description("Lista de críticas impeditivas de pré-validação TCE (presente em remessas bloqueadas — 422).")
        ));
        return schema;
    }
}
