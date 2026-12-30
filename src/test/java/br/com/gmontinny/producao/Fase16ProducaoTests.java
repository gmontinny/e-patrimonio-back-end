package br.com.gmontinny.producao;

import br.com.gmontinny.application.identity.IdentityStore;
import br.com.gmontinny.application.identity.LgpdCpfMasker;
import br.com.gmontinny.application.identity.PasswordResetMailPort;
import br.com.gmontinny.application.identity.PasswordResetService;
import br.com.gmontinny.infrastructure.integracao.mt.AplicMtXsdValidator;
import br.com.gmontinny.infrastructure.observability.CorrelationIdFilter;
import br.com.gmontinny.ports.http.HateoasPageBuilder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class Fase16ProducaoTests {

    @Test
    @DisplayName("LgpdCpfMasker mascara CPF mantendo apenas os 6 dígitos centrais")
    void mascaraCpfLgpd() {
        assertEquals("***.456.789-**", LgpdCpfMasker.mask("12345678901"));
        assertEquals("***.456.789-**", LgpdCpfMasker.mask("123.456.789-01"));
        assertNull(LgpdCpfMasker.mask(null));
    }

    @Test
    @DisplayName("AplicMtXsdValidator falha explicitamente (sem fail-open) se XSD estiver ausente")
    void xsdValidatorModoEstrito() {
        var validator = new AplicMtXsdValidator("/xsd/inexistente.xsd");
        assertThrows(AplicMtXsdValidator.XsdValidationException.class,
                () -> validator.validar("<CargaPatrimonial/>".getBytes()));
    }

    @Test
    @DisplayName("PasswordResetService: fluxo uso único sem enumeração de usuários")
    void fluxoRecuperacaoSenhaUsoUnico() {
        var store = mock(IdentityStore.class);
        @SuppressWarnings("unchecked")
        RedisTemplate<String, String> redis = mock(RedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RuntimeException("Redis offline em teste unitário"));

        var capturedToken = new AtomicReference<String>();
        PasswordResetMailPort mail = (to, nome, token) -> capturedToken.set(token);

        var service = new PasswordResetService(store, new BCryptPasswordEncoder(), redis, mail);

        // CPF inexistente não lança exceção nem envia e-mail
        when(store.findActiveUser("99999999999")).thenReturn(Optional.empty());
        assertDoesNotThrow(() -> service.requestReset("99999999999", "127.0.0.1"));
        assertNull(capturedToken.get());

        // CPF ativo gera token e envia e-mail
        var user = new IdentityStore.UserRecord("u-1", "12345678901", "Maria", "maria@mt.gov.br",
                null, LocalDate.now(), "oldHash", true, 1, "ADMIN", 2);
        when(store.findActiveUser("12345678901")).thenReturn(Optional.of(user));
        when(store.findUser("u-1")).thenReturn(Optional.of(user));

        service.requestReset("12345678901", "127.0.0.1");
        String token = capturedToken.get();
        assertNotNull(token);
        assertTrue(token.length() >= 32);

        // Reset consome token atomicamente e atualiza senha com version=2
        service.resetPassword(token, "NovaSenha@2026");
        verify(store, times(1)).updatePassword(eq("u-1"), anyString(), eq(2));

        // Reutilização do mesmo token falha (uso único!)
        assertThrows(IllegalArgumentException.class,
                () -> service.resetPassword(token, "OutraSenha@2026"));
    }

    @Test
    @DisplayName("CorrelationIdFilter propaga X-Correlation-Id existente, gera UUID se ausente e limpa MDC")
    void correlationIdFilterPropagaELimpaMdc() throws Exception {
        var filter = new CorrelationIdFilter();

        // Com header enviado pelo cliente
        var req1 = new MockHttpServletRequest("GET", "/api/v1/patrimonio/bens");
        req1.addHeader("X-Correlation-Id", "corr-frontend-123");
        var res1 = new MockHttpServletResponse();
        var seenMdc = new AtomicReference<String>();
        filter.doFilter(req1, res1, (r, s) -> seenMdc.set(MDC.get(CorrelationIdFilter.MDC_CORRELATION_ID)));
        assertEquals("corr-frontend-123", res1.getHeader("X-Correlation-Id"));
        assertEquals("corr-frontend-123", seenMdc.get());
        assertNull(MDC.get(CorrelationIdFilter.MDC_CORRELATION_ID), "MDC deve ser limpo após a requisição");

        // Sem header -> gera UUID automaticamente
        var req2 = new MockHttpServletRequest("GET", "/api/v1/patrimonio/bens");
        var res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, new MockFilterChain());
        assertNotNull(res2.getHeader("X-Correlation-Id"));
        assertFalse(res2.getHeader("X-Correlation-Id").isBlank());
    }

    @Test
    @DisplayName("HateoasPageBuilder constrói PagedModel com limites, ordenação e links first/prev/self/next/last")
    void hateoasPageBuilderLinksEMetadados() {
        var req = new MockHttpServletRequest("GET", "/api/v1/patrimonio/bens");
        req.setScheme("http");
        req.setServerName("localhost");
        req.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
        try {
            assertEquals(20, HateoasPageBuilder.sanitizeSize(null));
            assertEquals(200, HateoasPageBuilder.sanitizeSize(999));

            var sorted = HateoasPageBuilder.sort(List.of("B", "C", "A"), "nome,desc", Map.of("nome", s -> s));
            assertEquals(List.of("C", "B", "A"), sorted);

            var paged = HateoasPageBuilder.toPagedModel(List.of("1", "2", "3", "4", "5"), 1, 2, "nome,asc", Map.of("situacao", "ATIVO"));
            assertEquals(2, paged.getContent().size());
            assertEquals(5, paged.getMetadata().getTotalElements());
            assertEquals(3, paged.getMetadata().getTotalPages());
            assertEquals(1, paged.getMetadata().getNumber());
            assertTrue(paged.getLink("first").isPresent());
            assertTrue(paged.getLink("prev").isPresent());
            assertTrue(paged.getLink("self").isPresent());
            assertTrue(paged.getLink("next").isPresent());
            assertTrue(paged.getLink("last").isPresent());
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }
}
