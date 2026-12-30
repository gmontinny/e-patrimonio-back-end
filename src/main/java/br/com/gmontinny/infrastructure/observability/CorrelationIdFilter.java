package br.com.gmontinny.infrastructure.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Propaga o cabeçalho {@code X-Correlation-Id} (gerando UUID quando ausente)
 * para o {@link MDC} de logs estruturados, cabeçalho de resposta HTTP e auditoria no MongoDB.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String HEADER_CORRELATION_ID = "X-Correlation-Id";
    public static final String MDC_CORRELATION_ID = "correlationId";
    public static final String MDC_CLIENT_IP = "clientIp";
    public static final String MDC_USER_AGENT = "userAgent";

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res,
                                    FilterChain chain) throws ServletException, IOException {
        String corrId = req.getHeader(HEADER_CORRELATION_ID);
        if (corrId == null || corrId.isBlank() || corrId.length() > 100) {
            corrId = UUID.randomUUID().toString();
        } else {
            corrId = corrId.trim();
        }
        String clientIp = extractClientIp(req);
        String userAgent = req.getHeader("User-Agent");

        MDC.put(MDC_CORRELATION_ID, corrId);
        if (clientIp != null) MDC.put(MDC_CLIENT_IP, clientIp);
        if (userAgent != null) MDC.put(MDC_USER_AGENT, userAgent.length() > 255 ? userAgent.substring(0, 255) : userAgent);
        res.setHeader(HEADER_CORRELATION_ID, corrId);

        try {
            chain.doFilter(req, res);
        } finally {
            MDC.remove(MDC_CORRELATION_ID);
            MDC.remove(MDC_CLIENT_IP);
            MDC.remove(MDC_USER_AGENT);
        }
    }

    private static String extractClientIp(HttpServletRequest req) {
        String fwd = req.getHeader("X-Forwarded-For");
        if (fwd != null && !fwd.isBlank()) {
            return fwd.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }
}
