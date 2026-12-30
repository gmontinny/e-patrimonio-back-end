package br.com.gmontinny.application.storage;

import java.util.Optional;

/**
 * Porta de armazenamento de objetos (DDD Ports & Adapters).
 * Em produção/Docker utiliza Silo (pgsty/silo — S3-compatible via AWS SDK v2);
 * em testes unitários utiliza implementação em memória sem alterar o domínio.
 */
public interface ArquivoStoragePort {

    void putObject(String objectKey, byte[] content, String contentType);

    Optional<StoredObject> getObject(String objectKey);

    void deleteObject(String objectKey);

    boolean exists(String objectKey);

    record StoredObject(byte[] content, String contentType, long contentLength, String eTag) {}
}
