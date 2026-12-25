package br.com.gmontinny.application.identity;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

@Service
public class AuthService {

    private static final long ACCESS_TTL_SECONDS = 900;
    private static final long REFRESH_TTL_SECONDS = 86400 * 7;
    private static final String BLACKLIST_PREFIX = "blacklist:";

    private final IdentityStore store;
    private final PasswordEncoder passwords;
    private final byte[] secret;
    private final RedisTemplate<String, String> redis;

    public AuthService(IdentityStore store, PasswordEncoder passwords,
                       @Value("${auth.jwt.secret-base64}") String secretBase64,
                       RedisTemplate<String, String> redis) {
        this.store = store;
        this.passwords = passwords;
        this.secret = Base64.getDecoder().decode(secretBase64);
        this.redis = redis;
    }

    public TokenPair login(String cpf, String password) {
        var user = store.findActiveUser(cpf)
                .filter(u -> u.active())
                .orElseThrow(InvalidCredentials::new);
        if (!passwords.matches(password, user.passwordHash()))
            throw new InvalidCredentials();
        return issue(user.id());
    }

    public TokenPair refresh(String refreshToken) {
        var userId = store.findRefreshOwner(refreshToken)
                .orElseThrow(InvalidCredentials::new);
        if (!store.lockActiveUser(userId))
            throw new InvalidCredentials();
        if (!store.consumeRefresh(refreshToken, Instant.now()))
            throw new InvalidCredentials();
        return issue(userId);
    }

    public void logout(String refreshToken) {
        // Extrai o access token do contexto de segurança para colocar na blacklist
        var auth = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        store.revokeRefresh(refreshToken);
        if (auth != null && auth.getPrincipal() instanceof String userId) {
            try {
                // Busca a versão atual do usuário para calcular o jti correto
                // Usa o userId como chave de blacklist com TTL do access token
                redis.opsForValue().set(BLACKLIST_PREFIX + userId, "1",
                        Duration.ofSeconds(ACCESS_TTL_SECONDS));
            } catch (Exception ignored) {}
        }
    }

    public String validateAccessToken(String token) {
        try {
            var jwt = SignedJWT.parse(token);
            if (!jwt.verify(new MACVerifier(secret))) throw new InvalidCredentials();
            var claims = jwt.getJWTClaimsSet();
            if (claims.getExpirationTime().before(new Date())) throw new InvalidCredentials();
            var userId = claims.getSubject();
            // verifica blacklist no Redis
            try {
                if (Boolean.TRUE.equals(redis.hasKey(BLACKLIST_PREFIX + userId))) throw new InvalidCredentials();
            } catch (InvalidCredentials e) {
                throw e;
            } catch (Exception ignored) {}
            var user = store.findUser(userId).filter(IdentityStore.UserRecord::active)
                    .orElseThrow(InvalidCredentials::new);
            if (claims.getIntegerClaim("version") != user.version()) throw new InvalidCredentials();
            return userId;
        } catch (InvalidCredentials e) {
            throw e;
        } catch (Exception e) {
            throw new InvalidCredentials();
        }
    }

    private TokenPair issue(String userId) {
        try {
            var now = Instant.now();
            var user = store.findUser(userId).filter(IdentityStore.UserRecord::active)
                    .orElseThrow(InvalidCredentials::new);
            var claims = new JWTClaimsSet.Builder()
                    .subject(userId)
                    .issuer("gmontinny")
                    .claim("version", user.version())
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(ACCESS_TTL_SECONDS)))
                    .build();
            var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret));
            var refreshToken = UUID.randomUUID().toString();
            store.saveRefresh(refreshToken, userId, now.plusSeconds(REFRESH_TTL_SECONDS));
            return new TokenPair(jwt.serialize(), refreshToken);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public record TokenPair(String accessToken, String refreshToken) {}

    public static class InvalidCredentials extends RuntimeException {
        public InvalidCredentials() { super("credenciais inválidas"); }
    }
}
