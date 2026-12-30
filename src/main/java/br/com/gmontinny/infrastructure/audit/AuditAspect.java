package br.com.gmontinny.infrastructure.audit;

import br.com.gmontinny.infrastructure.observability.CorrelationIdFilter;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.MDC;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.Set;

@Aspect
@Component
public class AuditAspect {

    private static final Set<String> SENSITIVE_PARAM_NAMES = Set.of(
            "password", "newpassword", "senha", "token", "refreshtoken",
            "secretbase64", "secret");

    private final AuditWriter writer;

    public AuditAspect(AuditWriter writer) {
        this.writer = writer;
    }

    @AfterReturning("@annotation(auditable)")
    public void registrar(JoinPoint jp, Auditable auditable) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        var userId = auth != null ? String.valueOf(auth.getPrincipal()) : "anonymous";
        var payload = redactArgs(jp);
        writer.persistir(new AuditEvent(
                userId, auditable.operacao(), auditable.recurso(), payload,
                MDC.get(CorrelationIdFilter.MDC_CORRELATION_ID),
                MDC.get(CorrelationIdFilter.MDC_CLIENT_IP),
                MDC.get(CorrelationIdFilter.MDC_USER_AGENT)));
    }

    private String redactArgs(JoinPoint jp) {
        var sig = jp.getSignature();
        String[] paramNames = {};
        if (sig instanceof org.aspectj.lang.reflect.MethodSignature ms) {
            paramNames = ms.getParameterNames();
        }
        Object[] args = jp.getArgs();
        var sb = new StringBuilder("[");
        for (int i = 0; i < args.length; i++) {
            if (i > 0) sb.append(", ");
            String name = (i < paramNames.length) ? paramNames[i] : "arg" + i;
            if (SENSITIVE_PARAM_NAMES.contains(name.toLowerCase())) {
                sb.append(name).append("=[REDACTED]");
            } else {
                sb.append(name).append("=").append(formatValue(args[i]));
            }
        }
        sb.append("]");
        return sb.toString();
    }

    private String formatValue(Object arg) {
        if (arg == null) return "null";
        if (arg instanceof byte[] bytes) return "[binary " + bytes.length + " bytes]";
        if (arg instanceof InputStream) return "[binary stream]";
        if (arg instanceof MultipartFile mf) {
            return "[file name=" + mf.getOriginalFilename() + ", size=" + mf.getSize() + "]";
        }
        return String.valueOf(arg);
    }
}
