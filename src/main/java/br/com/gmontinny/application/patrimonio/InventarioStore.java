package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.InventarioAnual;

import java.util.List;
import java.util.Optional;

/**
 * Porta de persistência do subdomínio de Inventário Patrimonial Anual.
 */
public interface InventarioStore {

    InventarioAnual saveInventario(InventarioAnual inv);
    void updateInventario(InventarioAnual inv, int expectedVersion);
    Optional<InventarioAnual> findInventario(Long id);
    Optional<InventarioAnual> findInventarioByUgExercicio(Long ugId, int exercicio);
    List<InventarioAnual> findAllInventarios();
    void saveItemInventario(InventarioAnual.ItemInventario item);
    List<InventarioAnual.ItemInventario> findItensByInventario(Long inventarioId);
}
