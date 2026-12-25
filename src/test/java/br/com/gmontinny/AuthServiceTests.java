package br.com.gmontinny;

import br.com.gmontinny.application.identity.AccountService;
import br.com.gmontinny.application.identity.AuthService;
import br.com.gmontinny.application.identity.IdentityStore;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:auth;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.cloud.vault.enabled=false",
        "spring.docker.compose.enabled=false",
        "spring.mongodb.uri=mongodb://localhost:1/test?serverSelectionTimeoutMS=200&connectTimeoutMS=200",
        "spring.liquibase.contexts=test",
        "AUTH_JWT_SECRET_BASE64=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
class AuthServiceTests {
    @Autowired AuthService auth;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired AccountService accounts;
    @LocalServerPort int port;

    // IDs dos recursos criados no setup
    private Integer recursoAccounts;
    private Integer recursoPermissoes;

    @BeforeEach
    void setup() {
        jdbc.update("delete from auth_refresh_token");
        jdbc.update("delete from auth_permissao");
        jdbc.update("delete from auth_user");
        jdbc.update("delete from auth_recurso");
        jdbc.update("delete from auth_role");

        jdbc.update("insert into auth_user(id, cpf, nome, email, data_cadastro, password_hash, active, version) values (?, ?, ?, ?, current_date, ?, true, 0)",
                "user-1", "12345678901", "Admin Teste", "admin@teste.com", passwords.encode("senha-teste"));

        jdbc.update("insert into auth_recurso(nome, descricao, ordem, version) values ('accounts','Contas',1,0)");
        recursoAccounts = jdbc.queryForObject("select id from auth_recurso where nome = 'accounts'", Integer.class);
        jdbc.update("insert into auth_recurso(nome, descricao, ordem, version) values ('permissoes','Permissoes',2,0)");
        recursoPermissoes = jdbc.queryForObject("select id from auth_recurso where nome = 'permissoes'", Integer.class);
    }

    @Test
    void refreshRequiresActiveUserAndSuccessfulAtomicConsumption() {
        var store = mock(IdentityStore.class);
        var encoder = mock(PasswordEncoder.class);
        when(encoder.encode(anyString())).thenReturn("dummy");
        var service = new AuthService(store, encoder, "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", null);
        when(store.findRefreshOwner(anyString())).thenReturn(Optional.of("user-1"));

        assertThrows(AuthService.InvalidCredentials.class, () -> service.refresh("token"));
        verify(store, never()).consumeRefresh(anyString(), any());

        when(store.lockActiveUser("user-1")).thenReturn(true);
        assertThrows(AuthService.InvalidCredentials.class, () -> service.refresh("token"));
        verify(store, never()).saveRefresh(anyString(), anyString(), any());
    }

    @Test
    void loginSignsJwtAndRefreshRotates() throws Exception {
        var first = auth.login("12345678901", "senha-teste");
        var jwt = SignedJWT.parse(first.accessToken());
        assertTrue(jwt.verify(new MACVerifier(Base64.getDecoder().decode("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="))));
        assertEquals("user-1", jwt.getJWTClaimsSet().getSubject());
        var second = auth.refresh(first.refreshToken());
        assertNotEquals(first.refreshToken(), second.refreshToken());
        assertThrows(AuthService.InvalidCredentials.class, () -> auth.refresh(first.refreshToken()));
        assertNotNull(auth.refresh(second.refreshToken()));
    }

    @Test
    void rejectsIncorrectInactiveAndLegacyPasswords() {
        assertThrows(AuthService.InvalidCredentials.class, () -> auth.login("12345678901", "errada"));
        assertThrows(AuthService.InvalidCredentials.class, () -> auth.login("00000000000", "senha-teste"));
        var tokens = auth.login("12345678901", "senha-teste");
        jdbc.update("update auth_user set active = false where id = 'user-1'");
        assertThrows(AuthService.InvalidCredentials.class, () -> auth.refresh(tokens.refreshToken()));
        assertThrows(AuthService.InvalidCredentials.class, () -> auth.login("12345678901", "senha-teste"));
        jdbc.update("update auth_user set active = true, password_hash = '5f4dcc3b5aa765d61d8327deb882cf99' where id = 'user-1'");
        assertThrows(AuthService.InvalidCredentials.class, () -> auth.login("12345678901", "password"));
    }

    @Test
    void httpLoginWorksAndOtherRoutesStayDenied() throws Exception {
        var client = HttpClient.newHttpClient();
        var login = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"cpf\":\"12345678901\",\"password\":\"senha-teste\"}"))
                .build();
        var result = client.send(login, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, result.statusCode());
        assertTrue(result.body().contains("accessToken"));
        assertEquals("no-store", result.headers().firstValue("Cache-Control").orElseThrow());
        var denied = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/other"))
                .GET().build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(401, denied.statusCode());
    }

    @Test
    void httpValidatesAccessAndLogoutRevokesRefresh() throws Exception {
        var tokens = auth.login("12345678901", "senha-teste");
        var client = HttpClient.newHttpClient();
        assertEquals(403, getWithBearer(client, tokens.accessToken()));
        assertEquals(401, getWithBearer(client, "invalid"));
        var expired = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), new JWTClaimsSet.Builder()
                .subject("user-1").issuer("gmontinny").issueTime(Date.from(Instant.now().minusSeconds(120)))
                .expirationTime(Date.from(Instant.now().minusSeconds(60))).build());
        expired.sign(new MACSigner(new byte[32]));
        assertEquals(401, getWithBearer(client, expired.serialize()));
        var wrongKey = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), new JWTClaimsSet.Builder()
                .subject("user-1").issuer("gmontinny").issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(60))).build());
        byte[] key = new byte[32];
        key[0] = 1;
        wrongKey.sign(new MACSigner(key));
        assertEquals(401, getWithBearer(client, wrongKey.serialize()));
        jdbc.update("update auth_user set active = false where id = 'user-1'");
        assertEquals(401, getWithBearer(client, tokens.accessToken()));
        jdbc.update("update auth_user set active = true where id = 'user-1'");
        String body = "{\"refreshToken\":\"" + tokens.refreshToken() + "\"}";
        assertEquals(204, post(client, "/api/v1/auth/logout", body));
        assertEquals(204, post(client, "/api/v1/auth/logout", body));
        assertEquals(401, post(client, "/api/v1/auth/refresh", body));
    }

    @Test
    void managesAccountsAndPermissionsWithDefaultDenyAndVersions() throws Exception {
        var client = HttpClient.newHttpClient();
        var admin = auth.login("12345678901", "senha-teste");

        // Sem permissão → 403
        String create = "{\"cpf\":\"98765432100\",\"nome\":\"Novo Usuario\",\"email\":\"novo@teste.com\",\"password\":\"senha-segura-123\"}";
        assertEquals(403, request(client, "POST", "/api/v1/accounts", create, admin.accessToken()));

        // Concede permissão de inserir e consultar em accounts e permissoes
        jdbc.update("insert into auth_permissao(user_id, recurso_id, pode_inserir, pode_consultar, pode_alterar, pode_excluir, version) values ('user-1', ?, true, true, true, false, 0)", recursoAccounts);
        jdbc.update("insert into auth_permissao(user_id, recurso_id, pode_inserir, pode_consultar, pode_alterar, pode_excluir, version) values ('user-1', ?, true, true, true, true, 0)", recursoPermissoes);

        assertEquals(201, request(client, "POST", "/api/v1/accounts", create, admin.accessToken()));
        String id = jdbc.queryForObject("select id from auth_user where cpf = '98765432100'", String.class);
        assertEquals(200, request(client, "GET", "/api/v1/accounts/" + id, "", admin.accessToken()));

        // Novo usuário sem permissão → 403
        var user = auth.login("98765432100", "senha-segura-123");
        assertEquals(403, request(client, "GET", "/api/v1/accounts/" + id, "", user.accessToken()));

        // Define permissão de consultar accounts para o novo usuário
        String permPath = "/api/v1/accounts/" + id + "/permissoes/" + recursoAccounts;
        String permission = "{\"inserir\":false,\"consultar\":true,\"alterar\":false,\"excluir\":false}";
        assertEquals(204, request(client, "PUT", permPath, permission, admin.accessToken()));

        // Novo usuário agora pode consultar
        assertEquals(200, request(client, "GET", "/api/v1/accounts/" + id, "", user.accessToken()));
        assertTrue(accounts.allowed(id, recursoAccounts, AccountService.Operation.READ));
        assertFalse(accounts.allowed(id, recursoAccounts, AccountService.Operation.CREATE));
        assertFalse(accounts.allowed(id, recursoAccounts, AccountService.Operation.UPDATE));
        assertFalse(accounts.allowed(id, recursoAccounts, AccountService.Operation.DELETE));
        assertFalse(accounts.allowed(id, recursoPermissoes, AccountService.Operation.READ));

        // Atualiza permissão adicionando inserir
        String updated = "{\"inserir\":true,\"consultar\":true,\"alterar\":false,\"excluir\":false,\"version\":0}";
        assertEquals(204, request(client, "PUT", permPath, updated, admin.accessToken()));
        assertTrue(accounts.allowed(id, recursoAccounts, AccountService.Operation.CREATE));

        // Conflito de versão
        assertEquals(409, request(client, "PUT", permPath, updated, admin.accessToken()));
        assertEquals(409, request(client, "DELETE", permPath + "?version=0", "", admin.accessToken()));
        assertEquals(204, request(client, "DELETE", permPath + "?version=1", "", admin.accessToken()));
        assertEquals(403, request(client, "GET", "/api/v1/accounts/" + id, "", user.accessToken()));

        // Troca de senha invalida tokens
        assertEquals(204, request(client, "PUT", "/api/v1/accounts/" + id + "/password",
                "{\"password\":\"outra-senha-123\",\"version\":0}", admin.accessToken()));
        assertEquals(401, getWithBearer(client, user.accessToken()));
        assertThrows(AuthService.InvalidCredentials.class, () -> auth.refresh(user.refreshToken()));

        // Controle de versão no status
        assertEquals(409, request(client, "PUT", "/api/v1/accounts/" + id + "/status",
                "{\"active\":false,\"version\":0}", admin.accessToken()));
        assertEquals(204, request(client, "PUT", "/api/v1/accounts/" + id + "/status",
                "{\"active\":false,\"version\":1}", admin.accessToken()));
        assertThrows(AuthService.InvalidCredentials.class, () -> auth.login("98765432100", "outra-senha-123"));
    }

    private int request(HttpClient client, String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token).header("Content-Type", "application/json")
                .method(method, body.isEmpty() ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    private int getWithBearer(HttpClient client, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/accounts"))
                .header("Authorization", "Bearer " + token).GET().build();
        return client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    private int post(HttpClient client, String path, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
    }
}
