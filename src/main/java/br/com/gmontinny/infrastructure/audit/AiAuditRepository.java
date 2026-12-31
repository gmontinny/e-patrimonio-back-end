package br.com.gmontinny.infrastructure.audit;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface AiAuditRepository extends MongoRepository<AiAuditEvent, String> {
}
