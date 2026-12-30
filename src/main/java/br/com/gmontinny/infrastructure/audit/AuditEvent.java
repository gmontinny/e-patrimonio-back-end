package br.com.gmontinny.infrastructure.audit;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "audit_events")
public class AuditEvent {

    @Id
    private String id;
    @Indexed
    private String userId;
    private String operacao;
    @Indexed
    private String recurso;
    private String payload;
    @Indexed
    private String correlationId;
    private String clientIp;
    private String userAgent;
    @Indexed
    private Instant timestamp;

    public AuditEvent() {}

    public AuditEvent(String userId, String operacao, String recurso, String payload) {
        this(userId, operacao, recurso, payload, null, null, null);
    }

    public AuditEvent(String userId, String operacao, String recurso, String payload,
                      String correlationId, String clientIp, String userAgent) {
        this.userId = userId;
        this.operacao = operacao;
        this.recurso = recurso;
        this.payload = payload;
        this.correlationId = correlationId;
        this.clientIp = clientIp;
        this.userAgent = userAgent;
        this.timestamp = Instant.now();
    }

    public String getId() { return id; }
    public String getUserId() { return userId; }
    public String getOperacao() { return operacao; }
    public String getRecurso() { return recurso; }
    public String getPayload() { return payload; }
    public String getCorrelationId() { return correlationId; }
    public String getClientIp() { return clientIp; }
    public String getUserAgent() { return userAgent; }
    public Instant getTimestamp() { return timestamp; }
}
