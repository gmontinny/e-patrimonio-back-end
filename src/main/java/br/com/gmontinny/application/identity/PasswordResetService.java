package br.com.gmontinny.application.identity;

import br.com.gmontinny.infrastructure.audit.Auditable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fluxo seguro de recuperação de senha ("Esqueceu senha?") sem enumeração de usuários:
 * - Token criptográfico de uso único (32 bytes, SHA-256) com TTL de 15 minutos no Redis;
 * - Rate limit estrito por IP e CPF;
 * - Consumo atômico, atualização de senha com incremento de {@code version} e revogação de refresh tokens.
 */
@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final String TOKEN_PREFIX = "pwdreset:tok:";
    private static final String RL_IP_PREFIX = "pwdreset:rl:ip:";
    private static final String RL_CPF_PREFIX = "pwdreset:rl:cpf:";
    private static final Duration TOKEN_TTL = Duration.ofMinutes(15);
    private static final int MAX_PER_IP = 5;
    private static final int MAX_PER_CPF = 3;

    private final IdentityStore identityStore;
    private final PasswordEncoder passwordEncoder;
    private final RedisTemplate<String, String> redis;
    private final PasswordResetMailPort mailPort;
    private final SecureRandom secureRandom = new SecureRandom();

    // Fallback em memória para ambientes de teste unitário sem Redis
    private final Map<String, FallbackEntry> fallbackTokens = new ConcurrentHashMap<>();

    public PasswordResetService(IdentityStore identityStore,
                                PasswordEncoder passwordEncoder,
                                RedisTemplate<String, String> redis,
                                PasswordResetMailPort mailPort) {
        this.identityStore = identityStore;
        this.passwordEncoder = passwordEncoder;
        this.redis = redis;
        this.mailPort = mailPort;
    }

    public void requestReset(String cpf, String clientIp) {
        if (cpf == null || cpf.isBlank()) return;
        String cleanCpf = cpf.trim();

        // Rate limit estrito por IP e por hash de CPF (silencioso para evitar enumeração)
        if (!withinRateLimit(RL_IP_PREFIX + (clientIp != null ? clientIp : "unknown"), MAX_PER_IP)
                || !withinRateLimit(RL_CPF_PREFIX + sha256(cleanCpf), MAX_PER_CPF)) {
            log.warn("Rate limit de recuperação de senha atingido (ip={}).", clientIp);
            return;
        }

        var userOpt = identityStore.findActiveUser(cleanCpf).filter(IdentityStore.UserRecord::active);
        if (userOpt.isEmpty()) {
            // Sem enumeração de usuários: retorna silenciosamente
            return;
        }
        var user = userOpt.get();
        String rawToken = generateSecureToken();
        String tokenHash = sha256(rawToken);
        storeToken(tokenHash, user.id());

        if (user.email() != null && !user.email().isBlank()) {
            mailPort.sendResetLink(user.email(), user.nome(), rawToken);
        }
    }

    @Auditable(operacao = "RESET_SENHA", recurso = "account")
    public void resetPassword(String token, String newPassword) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Token de recuperação obrigatório.");
        }
        if (newPassword == null || newPassword.length() < 6) {
            throw new IllegalArgumentException("A nova senha deve ter no mínimo 6 caracteres.");
        }

        String tokenHash = sha256(token.trim());
        String userId = consumeTokenAtomically(tokenHash);
        if (userId == null) {
            throw new IllegalArgumentException("Token de recuperação inválido ou expirado.");
        }

        var user = identityStore.findUser(userId)
                .filter(IdentityStore.UserRecord::active)
                .orElseThrow(() -> new IllegalArgumentException("Conta inválida ou inativa."));

        // updatePassword incrementa @Version (invalidando JWTs antigos) e revoga refresh tokens ativos
        identityStore.updatePassword(user.id(), passwordEncoder.encode(newPassword), user.version());
    }

    private String generateSecureToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private void storeToken(String tokenHash, String userId) {
        String key = TOKEN_PREFIX + tokenHash;
        try {
            redis.opsForValue().set(key, userId, TOKEN_TTL);
        } catch (Exception e) {
            fallbackTokens.put(key, new FallbackEntry(userId, Instant.now().plus(TOKEN_TTL)));
        }
    }

    private String consumeTokenAtomically(String tokenHash) {
        String key = TOKEN_PREFIX + tokenHash;
        try {
            return redis.opsForValue().getAndDelete(key);
        } catch (Exception e) {
            FallbackEntry entry = fallbackTokens.remove(key);
            if (entry == null || entry.expiresAt().isBefore(Instant.now())) {
                return null;
            }
            return entry.userId();
        }
    }

    private boolean withinRateLimit(String key, int maxAllowed) {
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redis.expire(key, TOKEN_TTL);
            }
            return count == null || count <= maxAllowed;
        } catch (Exception e) {
            return true;
        }
    }

    private static String sha256(String value) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }

    private record FallbackEntry(String userId, Instant expiresAt) {}
}
