package br.com.gmontinny.it;

import br.com.gmontinny.application.catalogo.CatalogoService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "spring.cloud.vault.enabled=false",
                "spring.docker.compose.enabled=false",
                "spring.liquibase.contexts=test",
                "AUTH_JWT_SECRET_BASE64=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
        }
)
@Transactional
public abstract class AbstractIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(
                    DockerImageName.parse("postgis/postgis:17-3.5")
                            .asCompatibleSubstituteFor("postgres"))
                    .withDatabaseName("patrimonio_it")
                    .withUsername("sa")
                    .withPassword("sa");

    static final MongoDBContainer MONGO =
            new MongoDBContainer("mongo:8.0");

    static {
        POSTGRES.start();
        MONGO.start();
    }

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.mongodb.uri", MONGO::getReplicaSetUrl);
        // Redis não disponível nos ITs — fail-open via NoOpCacheManager
        registry.add("spring.data.redis.host", () -> "localhost");
        registry.add("spring.data.redis.port", () -> "16379");
    }

    @Autowired
    CatalogoService catalogoService;

    /** IDs dos registros de catálogo criados no setup — acessíveis pelas subclasses */
    protected Long subgrupoId;
    protected Long marcaId;
    protected Long setorId;
    protected Long materialId;
    protected Long modeloId;
    protected Long localId;
    protected Long fornecedorId;

    @BeforeEach
    void criarCatalogo() {
        subgrupoId   = catalogoService.criarSubgrupo("Subgrupo IT");
        marcaId      = catalogoService.criarMarca("Marca IT");
        setorId      = catalogoService.criarSetor("Setor IT");
        materialId   = catalogoService.criarMaterial("Material IT", subgrupoId);
        modeloId     = catalogoService.criarModelo("Modelo IT", marcaId);
        localId      = catalogoService.criarLocal("Local IT", setorId);
        fornecedorId = catalogoService.criarFornecedor(
                "Fornecedor IT", "Fornecedor IT", "00.000.000/0001-91",
                "contato@fornecedor.it", null, null, null, "Rua IT, 1", "Bairro IT");
    }
}
