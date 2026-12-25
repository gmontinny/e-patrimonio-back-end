package br.com.gmontinny.infrastructure.audit;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Arrays;

@Aspect
@Component
public class AuditAspect {

    private final AuditWriter writer;

    public AuditAspect(AuditWriter writer) {
        this.writer = writer;
    }

    @AfterReturning("@annotation(auditable)")
    public void registrar(JoinPoint jp, Auditable auditable) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        var userId = auth != null ? String.valueOf(auth.getPrincipal()) : "anonymous";
        var payload = Arrays.toString(jp.getArgs());
        writer.persistir(new AuditEvent(userId, auditable.operacao(), auditable.recurso(), payload));
    }
}
