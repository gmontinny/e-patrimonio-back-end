package br.com.gmontinny.infrastructure.audit;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
public class AuditWriter {

    private final MongoTemplate mongo;

    public AuditWriter(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Async
    public void persistir(AuditEvent event) {
        try {
            mongo.save(event);
        } catch (Exception e) {
            // auditoria não deve impactar o fluxo principal
        }
    }
}
