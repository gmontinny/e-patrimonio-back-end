package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.InventarioAnual;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * Serviço de aplicação coeso para Campanhas de Inventário Patrimonial Anual.
 */
@Service
public class InventarioService {

    private final EnteStore enteStore;
    private final InventarioStore inventarioStore;

    public InventarioService(EnteStore enteStore, InventarioStore inventarioStore) {
        this.enteStore = enteStore;
        this.inventarioStore = inventarioStore;
    }

    @Auditable(operacao = "CRIAR", recurso = "inventario")
    public InventarioAnual criarInventario(Long ugId, int exercicio,
                                           String numeroPortaria, LocalDate dataInicio) {
        enteStore.findUnidadeGestora(ugId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("unidade gestora não encontrada"));
        if (inventarioStore.findInventarioByUgExercicio(ugId, exercicio).isPresent())
            throw new PatrimonioService.BemJaCadastrado("inventário já existe para este exercício");
        return inventarioStore.saveInventario(new InventarioAnual(ugId, exercicio, numeroPortaria, dataInicio));
    }

    public InventarioAnual findInventario(Long id) {
        return inventarioStore.findInventario(id)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("inventário não encontrado"));
    }

    public List<InventarioAnual> listarInventarios(Long unidadeGestoraId, Integer exercicio) {
        return inventarioStore.findAllInventarios().stream()
                .filter(i -> unidadeGestoraId == null || unidadeGestoraId.equals(i.getUnidadeGestoraId()))
                .filter(i -> exercicio == null || exercicio.equals(i.getExercicio()))
                .toList();
    }

    @Auditable(operacao = "INICIAR_INVENTARIO", recurso = "inventario")
    public InventarioAnual iniciarInventario(Long id, int version) {
        var inv = inventarioStore.findInventario(id)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("inventário não encontrado"));
        inv.iniciar();
        inventarioStore.updateInventario(inv, version);
        return inv;
    }

    @Auditable(operacao = "ENCERRAR_INVENTARIO", recurso = "inventario")
    public InventarioAnual encerrarInventario(Long id, LocalDate dataEncerramento, int version) {
        var inv = inventarioStore.findInventario(id)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("inventário não encontrado"));
        inv.encerrar(dataEncerramento);
        inventarioStore.updateInventario(inv, version);
        return inv;
    }

    @Auditable(operacao = "REGISTRAR_ITEM_INVENTARIO", recurso = "inventario")
    public InventarioAnual.ItemInventario registrarItem(Long inventarioId, String bemId,
                                                        InventarioAnual.ResultadoItem resultado,
                                                        String observacao) {
        inventarioStore.findInventario(inventarioId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("inventário não encontrado"));
        var item = new InventarioAnual.ItemInventario(null, inventarioId, bemId, resultado, observacao);
        inventarioStore.saveItemInventario(item);
        return item;
    }

    public List<InventarioAnual.ItemInventario> itensInventario(Long inventarioId) {
        inventarioStore.findInventario(inventarioId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("inventário não encontrado"));
        return inventarioStore.findItensByInventario(inventarioId);
    }
}
