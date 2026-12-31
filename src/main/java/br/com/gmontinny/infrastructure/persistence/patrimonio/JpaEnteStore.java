package br.com.gmontinny.infrastructure.persistence.patrimonio;

import br.com.gmontinny.application.patrimonio.EnteStore;
import br.com.gmontinny.domain.patrimonio.Ente;
import br.com.gmontinny.domain.patrimonio.UnidadeGestora;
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
public class JpaEnteStore implements EnteStore {

    private final EntityManager em;

    public JpaEnteStore(EntityManager em) {
        this.em = em;
    }

    @Override
    public Ente saveEnte(Ente ente) {
        var e = new EnteEntity();
        e.nome = ente.getNome();
        e.uf = ente.getUf();
        e.codigoIbge = ente.getCodigoIbge();
        e.esfera = ente.getEsfera().name();
        e.cnpj = ente.getCnpj();
        em.persist(e);
        em.flush();
        return toDomainEnte(e);
    }

    @Override
    public Ente updateEnte(Ente ente, int expectedVersion) {
        var e = em.find(EnteEntity.class, ente.getId());
        if (e == null) throw new IllegalArgumentException("ente não encontrado");
        if (e.version != expectedVersion) throw new OptimisticLockException();
        e.nome = ente.getNome();
        e.uf = ente.getUf();
        e.codigoIbge = ente.getCodigoIbge();
        e.esfera = ente.getEsfera().name();
        e.cnpj = ente.getCnpj();
        em.flush();
        return toDomainEnte(e);
    }

    @Override
    public Optional<Ente> findEnte(Long id) {
        return Optional.ofNullable(em.find(EnteEntity.class, id)).map(this::toDomainEnte);
    }

    @Override
    public Optional<Ente> findEnteByCodigoIbge(String codigoIbge) {
        return em.createQuery("select e from EnteEntity e where e.codigoIbge = :ibge", EnteEntity.class)
                .setParameter("ibge", codigoIbge)
                .setMaxResults(1)
                .getResultStream()
                .map(this::toDomainEnte)
                .findFirst();
    }

    @Override
    public boolean existsEnteByCnpj(String cnpj) {
        Long count = em.createQuery("select count(e) from EnteEntity e where e.cnpj = :cnpj", Long.class)
                .setParameter("cnpj", cnpj)
                .getSingleResult();
        return count != null && count > 0;
    }

    @Override
    public List<Ente> findAllEntes() {
        return em.createQuery("select e from EnteEntity e order by e.uf, e.nome", EnteEntity.class)
                .getResultList().stream().map(this::toDomainEnte).toList();
    }

    @Override
    public UnidadeGestora saveUnidadeGestora(UnidadeGestora ug) {
        var e = new UnidadeGestoraEntity();
        e.enteId = ug.getEnteId();
        e.codigo = ug.getCodigo();
        e.nome = ug.getNome();
        em.persist(e);
        em.flush();
        return toDomainUg(e);
    }

    @Override
    public UnidadeGestora updateUnidadeGestora(UnidadeGestora ug, int expectedVersion) {
        var e = em.find(UnidadeGestoraEntity.class, ug.getId());
        if (e == null) throw new IllegalArgumentException("unidade gestora não encontrada");
        if (e.version != expectedVersion) throw new OptimisticLockException();
        e.codigo = ug.getCodigo();
        e.nome = ug.getNome();
        em.flush();
        return toDomainUg(e);
    }

    @Override
    public Optional<UnidadeGestora> findUnidadeGestora(Long id) {
        return Optional.ofNullable(em.find(UnidadeGestoraEntity.class, id)).map(this::toDomainUg);
    }

    @Override
    public List<UnidadeGestora> findUnidadesGestorasByEnte(Long enteId) {
        return em.createQuery(
                "select u from UnidadeGestoraEntity u where u.enteId = :id",
                UnidadeGestoraEntity.class)
                .setParameter("id", enteId).getResultList().stream()
                .map(this::toDomainUg).toList();
    }

    @Override
    public List<UnidadeGestora> findAllUnidadesGestoras() {
        return em.createQuery("select u from UnidadeGestoraEntity u", UnidadeGestoraEntity.class)
                .getResultList().stream().map(this::toDomainUg).toList();
    }

    private Ente toDomainEnte(EnteEntity e) {
        return new Ente(e.id, (int) e.version, e.nome, e.uf, e.codigoIbge,
                Ente.Esfera.valueOf(e.esfera), e.cnpj);
    }

    private UnidadeGestora toDomainUg(UnidadeGestoraEntity e) {
        return new UnidadeGestora(e.id, (int) e.version, e.enteId, e.codigo, e.nome);
    }
}
