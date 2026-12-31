package br.com.gmontinny.infrastructure.audit;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * Trilha de auditoria específica para governança de IA Generativa (CGE-MT / LGPD).
 * Registra cada interação do Agente Patrimonial na coleção {@code ai_audit_events}
 * com mascaramento prévio de PII (CPFs), provedor/modelo utilizado, tools acionadas e correlationId.
 */
@Document(collection = "ai_audit_events")
public class AiAuditEvent {

    @Id
    private String id;
    private String userId;
    private Long unidadeGestoraId;
    private String correlationId;
    private String operacao;
    private String provider;
    private String model;
    private boolean fallbackMode;
    private List<String> toolsAcionadas;
    private String promptMascarado;
    private int tokensEstimados;
    private Instant timestamp;

    public AiAuditEvent() {}

    public AiAuditEvent(String userId, Long unidadeGestoraId, String correlationId,
                        String operacao, String provider, String model, boolean fallbackMode,
                        List<String> toolsAcionadas, String promptMascarado,
                        int tokensEstimados, Instant timestamp) {
        this.userId = userId;
        this.unidadeGestoraId = unidadeGestoraId;
        this.correlationId = correlationId;
        this.operacao = operacao;
        this.provider = provider;
        this.model = model;
        this.fallbackMode = fallbackMode;
        this.toolsAcionadas = toolsAcionadas;
        this.promptMascarado = promptMascarado;
        this.tokensEstimados = tokensEstimados;
        this.timestamp = timestamp;
    }

    public String getId() { return id; }
    public String getUserId() { return userId; }
    public Long getUnidadeGestoraId() { return unidadeGestoraId; }
    public String getCorrelationId() { return correlationId; }
    public String getOperacao() { return operacao; }
    public String getProvider() { return provider; }
    public String getModel() { return model; }
    public boolean isFallbackMode() { return fallbackMode; }
    public List<String> getToolsAcionadas() { return toolsAcionadas; }
    public String getPromptMascarado() { return promptMascarado; }
    public int getTokensEstimados() { return tokensEstimados; }
    public Instant getTimestamp() { return timestamp; }
}
