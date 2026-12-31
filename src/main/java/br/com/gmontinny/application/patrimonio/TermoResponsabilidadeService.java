package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.TermoResponsabilidade;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * Serviço de aplicação coeso para Termos de Responsabilidade e Guarda Patrimonial.
 */
@Service
public class TermoResponsabilidadeService {

    private final BemStore bemStore;
    private final TermoStore termoStore;

    public TermoResponsabilidadeService(BemStore bemStore, TermoStore termoStore) {
        this.bemStore = bemStore;
        this.termoStore = termoStore;
    }

    @Auditable(operacao = "EMITIR_TERMO", recurso = "bem_patrimonial")
    public TermoResponsabilidade emitirTermo(String bemId, String guardiaoUserId, LocalDate dataEmissao) {
        bemStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        termoStore.findTermoVigenteByBem(bemId).ifPresent(t -> {
            t.encerrar(dataEmissao.minusDays(1));
            termoStore.updateTermoResponsabilidade(t, t.getVersion());
        });
        var termo = new TermoResponsabilidade(bemId, guardiaoUserId, dataEmissao);
        termoStore.saveTermoResponsabilidade(termo);
        return termo;
    }

    @Auditable(operacao = "ENCERRAR_TERMO", recurso = "bem_patrimonial")
    public TermoResponsabilidade encerrarTermo(String bemId, LocalDate dataEncerramento, int version) {
        var termo = termoStore.findTermoVigenteByBem(bemId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("termo vigente não encontrado"));
        termo.encerrar(dataEncerramento);
        termoStore.updateTermoResponsabilidade(termo, version);
        return termo;
    }

    public List<TermoResponsabilidade> historicoTermos(String bemId) {
        bemStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        return termoStore.findTermosByBem(bemId);
    }
}
