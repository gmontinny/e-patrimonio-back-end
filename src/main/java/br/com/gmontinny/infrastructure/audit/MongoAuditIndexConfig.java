package br.com.gmontinny.infrastructure.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.stereotype.Component;

/**
 * Garante a criação idempotente dos índices de governança e consulta rápida na coleção
 * {@code audit_events} do MongoDB ({@code timestamp}, {@code userId}, {@code recurso}, {@code correlationId}).
 */
@Component
public class MongoAuditIndexConfig {

    private static final Logger log = LoggerFactory.getLogger(MongoAuditIndexConfig.class);

    private final MongoTemplate mongoTemplate;

    public MongoAuditIndexConfig(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ensureIndexes() {
        try {
            var ops = mongoTemplate.indexOps(AuditEvent.class);
            ops.createIndex(new Index().on("timestamp", Sort.Direction.DESC).named("idx_audit_timestamp"));
            ops.createIndex(new Index().on("userId", Sort.Direction.ASC).on("timestamp", Sort.Direction.DESC).named("idx_audit_user_ts"));
            ops.createIndex(new Index().on("recurso", Sort.Direction.ASC).on("timestamp", Sort.Direction.DESC).named("idx_audit_recurso_ts"));
            ops.createIndex(new Index().on("correlationId", Sort.Direction.ASC).named("idx_audit_correlation_id"));
            var aiOps = mongoTemplate.indexOps(AiAuditEvent.class);
            aiOps.createIndex(new Index().on("timestamp", Sort.Direction.DESC).named("idx_ai_audit_timestamp"));
            aiOps.createIndex(new Index().on("userId", Sort.Direction.ASC).on("timestamp", Sort.Direction.DESC).named("idx_ai_audit_user_ts"));
            aiOps.createIndex(new Index().on("correlationId", Sort.Direction.ASC).named("idx_ai_audit_correlation_id"));
            log.info("Índices de auditoria MongoDB verificados em 'audit_events' e 'ai_audit_events'.");
        } catch (Exception e) {
            log.debug("Ignorando criação de índices MongoDB (banco indisponível em teste): {}", e.getMessage());
        }
    }
}
