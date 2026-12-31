package br.com.gmontinny.infrastructure.persistence.patrimonio;

import br.com.gmontinny.application.patrimonio.TermoStore;
import br.com.gmontinny.domain.patrimonio.TermoResponsabilidade;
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
public class JpaTermoStore implements TermoStore {

    private final EntityManager em;

    public JpaTermoStore(EntityManager em) {
        this.em = em;
    }

    @Override
    public void saveTermoResponsabilidade(TermoResponsabilidade termo) {
        var e = new TermoResponsabilidadeEntity();
        e.bemId = termo.getBemId();
        e.guardiaoUserId = termo.getGuardiaoUserId();
        e.dataEmissao = termo.getDataEmissao();
        e.situacao = termo.getSituacao().name();
        e.dataEncerramento = termo.getDataEncerramento();
        em.persist(e);
        em.flush();
    }

    @Override
    public void updateTermoResponsabilidade(TermoResponsabilidade termo, int expectedVersion) {
        var e = em.find(TermoResponsabilidadeEntity.class, termo.getId());
        if (e == null) throw new IllegalArgumentException("termo não encontrado");
        if (e.version != expectedVersion) throw new OptimisticLockException();
        e.situacao = termo.getSituacao().name();
        e.dataEncerramento = termo.getDataEncerramento();
    }

    @Override
    public List<TermoResponsabilidade> findTermosByBem(String bemId) {
        return em.createQuery(
                "select t from TermoResponsabilidadeEntity t where t.bemId = :id order by t.dataEmissao desc",
                TermoResponsabilidadeEntity.class)
                .setParameter("id", bemId).getResultList().stream()
                .map(this::toDomainTermo).toList();
    }

    @Override
    public Optional<TermoResponsabilidade> findTermoVigenteByBem(String bemId) {
        return em.createQuery(
                "select t from TermoResponsabilidadeEntity t where t.bemId = :id and t.situacao = 'VIGENTE'",
                TermoResponsabilidadeEntity.class)
                .setParameter("id", bemId).setMaxResults(1).getResultStream()
                .map(this::toDomainTermo).findFirst();
    }

    private TermoResponsabilidade toDomainTermo(TermoResponsabilidadeEntity e) {
        return new TermoResponsabilidade(e.id, (int) e.version, e.bemId, e.guardiaoUserId,
                e.dataEmissao, TermoResponsabilidade.Situacao.valueOf(e.situacao),
                e.dataEncerramento);
    }
}
