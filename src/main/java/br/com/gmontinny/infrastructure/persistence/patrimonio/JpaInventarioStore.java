package br.com.gmontinny.infrastructure.persistence.patrimonio;

import br.com.gmontinny.application.patrimonio.InventarioStore;
import br.com.gmontinny.domain.patrimonio.InventarioAnual;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
@Primary
@Transactional
public class JpaInventarioStore implements InventarioStore {

    private final EntityManager em;

    public JpaInventarioStore(EntityManager em) {
        this.em = em;
    }

    @Override
    public InventarioAnual saveInventario(InventarioAnual inv) {
        var e = new InventarioAnualEntity();
        e.unidadeGestoraId = inv.getUnidadeGestoraId();
        e.exercicio = inv.getExercicio();
        e.numeroPortaria = inv.getNumeroPortaria();
        e.situacao = inv.getSituacao().name();
        e.dataInicio = inv.getDataInicio();
        e.dataEncerramento = inv.getDataEncerramento();
        em.persist(e);
        em.flush();
        return toDomain(e);
    }

    @Override
    public void updateInventario(InventarioAnual inv, int expectedVersion) {
        var e = em.find(InventarioAnualEntity.class, inv.getId());
        if (e == null) throw new IllegalArgumentException("inventário não encontrado");
        if (e.version != expectedVersion) throw new OptimisticLockException();
        e.situacao = inv.getSituacao().name();
        e.dataEncerramento = inv.getDataEncerramento();
    }

    @Override
    public Optional<InventarioAnual> findInventario(Long id) {
        return Optional.ofNullable(em.find(InventarioAnualEntity.class, id)).map(this::toDomain);
    }

    @Override
    public Optional<InventarioAnual> findInventarioByUgExercicio(Long ugId, int exercicio) {
        return em.createQuery(
                "select i from InventarioAnualEntity i where i.unidadeGestoraId = :ug and i.exercicio = :ex",
                InventarioAnualEntity.class)
                .setParameter("ug", ugId).setParameter("ex", exercicio)
                .setMaxResults(1).getResultStream()
                .map(this::toDomain)
                .findFirst();
    }

    @Override
    public List<InventarioAnual> findAllInventarios() {
        return em.createQuery(
                "select i from InventarioAnualEntity i order by i.exercicio desc, i.id desc",
                InventarioAnualEntity.class)
                .getResultList().stream().map(this::toDomain).toList();
    }

    @Override
    public void saveItemInventario(InventarioAnual.ItemInventario item) {
        var e = new InventarioItemEntity();
        e.inventarioId = item.inventarioId();
        e.bemId = item.bemId();
        e.resultado = item.resultado().name();
        e.observacao = item.observacao();
        em.persist(e);
        em.flush();
    }

    @Override
    public List<InventarioAnual.ItemInventario> findItensByInventario(Long inventarioId) {
        return em.createQuery(
                "select i from InventarioItemEntity i where i.inventarioId = :id",
                InventarioItemEntity.class)
                .setParameter("id", inventarioId).getResultList().stream()
                .map(e -> new InventarioAnual.ItemInventario(e.id, e.inventarioId, e.bemId,
                        InventarioAnual.ResultadoItem.valueOf(e.resultado), e.observacao))
                .toList();
    }

    private InventarioAnual toDomain(InventarioAnualEntity e) {
        return new InventarioAnual(e.id, (int) e.version, e.unidadeGestoraId,
                e.exercicio, e.numeroPortaria,
                InventarioAnual.Situacao.valueOf(e.situacao),
                e.dataInicio, e.dataEncerramento);
    }
}
