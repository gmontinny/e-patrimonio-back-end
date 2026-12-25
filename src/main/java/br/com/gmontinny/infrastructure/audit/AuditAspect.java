package br.com.gmontinny.infrastructure.audit;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Arrays;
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
        writer.persistir(new AuditEvent(userId, auditable.operacao(), auditable.recurso(), payload));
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
                sb.append(name).append("=").append(args[i]);
            }
        }
        sb.append("]");
        return sb.toString();
    }
}
