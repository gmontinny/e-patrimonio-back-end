package br.com.gmontinny.infrastructure.observability;

import br.com.gmontinny.application.storage.ArquivoStoragePort;
import br.com.gmontinny.infrastructure.storage.SiloS3StorageAdapter;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("silo")
public class SiloHealthIndicator implements HealthIndicator {

    private final ArquivoStoragePort storage;

    public SiloHealthIndicator(ArquivoStoragePort storage) {
        this.storage = storage;
    }

    @Override
    public Health health() {
        if (!(storage instanceof SiloS3StorageAdapter)) {
            return Health.up().withDetail("mode", "in-memory").build();
        }
        try {
            // headObject em chave de probe valida conectividade HTTP/S3 sem modificar dados
            storage.exists("__healthcheck__");
            return Health.up().withDetail("mode", "silo-s3").build();
        } catch (Exception e) {
            return Health.down(e).withDetail("mode", "silo-s3").build();
        }
    }
}
