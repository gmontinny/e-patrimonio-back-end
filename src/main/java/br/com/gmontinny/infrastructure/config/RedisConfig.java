package br.com.gmontinny.infrastructure.config;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.redis.lettuce.cas.LettuceBasedProxyManager;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.http.HttpStatus;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

@Configuration
@EnableCaching
public class RedisConfig {

    @Bean
    @ConditionalOnBean(RedisConnectionFactory.class)
    public RedisTemplate<String, String> redisTemplate(RedisConnectionFactory factory) {
        var template = new RedisTemplate<String, String>();
        template.setConnectionFactory(factory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(new StringRedisSerializer());
        return template;
    }

    @Bean
    @ConditionalOnBean(RedisConnectionFactory.class)
    public CacheManager redisCacheManager(RedisConnectionFactory factory) {
        var defaultConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .disableCachingNullValues();

        var perCache = Map.of(
                "recursos",    defaultConfig.entryTtl(Duration.ofHours(1)),
                "roles",       defaultConfig.entryTtl(Duration.ofHours(1)),
                "permissoes",  defaultConfig.entryTtl(Duration.ofMinutes(5)),
                "grupos",      defaultConfig.entryTtl(Duration.ofHours(1)),
                "subgrupos",   defaultConfig.entryTtl(Duration.ofHours(1)),
                "marcas",      defaultConfig.entryTtl(Duration.ofHours(1)),
                "secretarias", defaultConfig.entryTtl(Duration.ofHours(1)),
                "setores",     defaultConfig.entryTtl(Duration.ofHours(1)),
                "materiais",   defaultConfig.entryTtl(Duration.ofHours(1)),
                "modelos",     defaultConfig.entryTtl(Duration.ofHours(1))
        );

        // locais e fornecedores adicionados separadamente (Map.of tem limite de 10 entradas)
        var perCache2 = Map.of(
                "locais",       defaultConfig.entryTtl(Duration.ofHours(1)),
                "fornecedores", defaultConfig.entryTtl(Duration.ofHours(1))
        );

        var allCaches = new java.util.HashMap<>(perCache);
        allCaches.putAll(perCache2);

        return RedisCacheManager.builder(factory)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(allCaches)
                .build();
    }

    @Bean
    @ConditionalOnMissingBean(CacheManager.class)
    public CacheManager noOpCacheManager() {
        return new NoOpCacheManager();
    }

    @Bean
    @ConditionalOnBean(RedisConnectionFactory.class)
    public ProxyManager<String> bucketProxyManager(RedisConnectionFactory factory) {
        var lettuceFactory = (LettuceConnectionFactory) factory;
        var redisClient = (io.lettuce.core.RedisClient) lettuceFactory.getNativeClient();
        StatefulRedisConnection<String, byte[]> connection =
                redisClient.connect(RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE));
        return LettuceBasedProxyManager.builderFor(connection).build();
    }

    @Component
    public static class RateLimitFilter extends OncePerRequestFilter {

        private final @Nullable ProxyManager<String> proxyManager;

        public RateLimitFilter(@Nullable ProxyManager<String> proxyManager) {
            this.proxyManager = proxyManager;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res,
                                        FilterChain chain) throws ServletException, IOException {
            if (proxyManager == null) { chain.doFilter(req, res); return; }
            try {
                var ip = req.getRemoteAddr();
                var bucket = proxyManager.builder().build(ip, this::bucketConfig);
                var probe = bucket.tryConsumeAndReturnRemaining(1);
                if (probe.isConsumed()) {
                    chain.doFilter(req, res);
                } else {
                    long retryAfter = probe.getNanosToWaitForRefill() / 1_000_000_000L + 1;
                    res.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                    res.setHeader("Retry-After", String.valueOf(retryAfter));
                    res.getWriter().write("Too many requests");
                }
            } catch (Exception e) {
                chain.doFilter(req, res);
            }
        }

        private BucketConfiguration bucketConfig() {
            return BucketConfiguration.builder()
                    .addLimit(Bandwidth.builder()
                            .capacity(100)
                            .refillGreedy(100, Duration.ofMinutes(1))
                            .build())
                    .build();
        }
    }
}
