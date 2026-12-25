package br.com.gmontinny;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:context;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.cloud.vault.enabled=false",
        "spring.docker.compose.enabled=false",
        "spring.mongodb.uri=mongodb://localhost:1/test?serverSelectionTimeoutMS=200&connectTimeoutMS=200",
        "spring.liquibase.contexts=test",
        "AUTH_JWT_SECRET_BASE64=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
class GmontinnyApplicationTests {

    @Test
    void contextLoads() {
    }

}
