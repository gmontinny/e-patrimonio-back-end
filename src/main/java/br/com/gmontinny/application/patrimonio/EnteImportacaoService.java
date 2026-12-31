package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.Ente;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Importação sob demanda e idempotente de entes públicos (União, Estados e Municípios)
 * a partir das APIs oficiais do Tesouro Nacional (SICONFI) e do IBGE.
 */
@Service
public class EnteImportacaoService {

    private static final Pattern UF_PATTERN = Pattern.compile("^[A-Z]{2}$");

    private final PatrimonioStore store;
    private final SiconfiIbgeClient client;

    public EnteImportacaoService(PatrimonioStore store, SiconfiIbgeClient client) {
        this.store = store;
        this.client = client;
    }

    @Auditable(operacao = "IMPORTAR_ENTES", recurso = "ente")
    public ResumoImportacaoEntes importarPorUf(String uf) {
        String ufNorm = (uf == null || uf.isBlank()) ? "MT" : uf.trim().toUpperCase(Locale.ROOT);
        if (!"ALL".equals(ufNorm) && !UF_PATTERN.matcher(ufNorm).matches()) {
            throw new IllegalArgumentException("UF inválida: informe uma sigla de 2 letras (ex.: MT) ou ALL");
        }

        List<SiconfiIbgeClient.EnteExterno> externos = client.buscarEntesPorUf(ufNorm);
        int importados = 0;
        int ignorados = 0;

        for (var ext : externos) {
            boolean jaExiste = store.findEnteByCodigoIbge(ext.codigoIbge()).isPresent()
                    || store.existsEnteByCnpj(ext.cnpj());
            if (jaExiste) {
                ignorados++;
                continue;
            }
            store.saveEnte(new Ente(ext.nome(), ext.uf(), ext.codigoIbge(), ext.esfera(), ext.cnpj()));
            importados++;
        }

        return new ResumoImportacaoEntes(ufNorm, importados, ignorados, externos.size());
    }

    public record ResumoImportacaoEntes(
            String uf,
            int importados,
            int ignoradosJaExistentes,
            int totalConsultados
    ) {}
}
