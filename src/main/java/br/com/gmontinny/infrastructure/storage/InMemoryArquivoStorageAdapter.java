package br.com.gmontinny.infrastructure.storage;

import br.com.gmontinny.application.storage.ArquivoStoragePort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fallback em memória usado automaticamente quando {@code storage.silo.enabled=false}
 * (testes unitários e desenvolvimento local sem container Silo).
 */
@Component
@ConditionalOnProperty(prefix = "storage.silo", name = "enabled", havingValue = "false", matchIfMissing = true)
public class InMemoryArquivoStorageAdapter implements ArquivoStoragePort {

    private final Map<String, StoredObject> store = new ConcurrentHashMap<>();

    @Override
    public void putObject(String objectKey, byte[] content, String contentType) {
        byte[] copy = content.clone();
        store.put(objectKey, new StoredObject(copy, contentType, copy.length, md5Hex(copy)));
    }

    @Override
    public Optional<StoredObject> getObject(String objectKey) {
        StoredObject obj = store.get(objectKey);
        if (obj == null) return Optional.empty();
        return Optional.of(new StoredObject(obj.content().clone(), obj.contentType(), obj.contentLength(), obj.eTag()));
    }

    @Override
    public void deleteObject(String objectKey) {
        store.remove(objectKey);
    }

    @Override
    public boolean exists(String objectKey) {
        return store.containsKey(objectKey);
    }

    public void clear() {
        store.clear();
    }

    private static String md5Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(bytes));
        } catch (Exception e) {
            return String.valueOf(bytes.length);
        }
    }
}
