package br.com.gmontinny.infrastructure.audit;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "audit_events")
public class AuditEvent {

    @Id
    private String id;
    private String userId;
    private String operacao;
    private String recurso;
    private String payload;
    private Instant timestamp;

    public AuditEvent(String userId, String operacao, String recurso, String payload) {
        this.userId = userId;
        this.operacao = operacao;
        this.recurso = recurso;
        this.payload = payload;
        this.timestamp = Instant.now();
    }

    public String getId() { return id; }
    public String getUserId() { return userId; }
    public String getOperacao() { return operacao; }
    public String getRecurso() { return recurso; }
    public String getPayload() { return payload; }
    public Instant getTimestamp() { return timestamp; }
}
