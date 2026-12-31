package br.com.gmontinny.infrastructure.persistence.patrimonio;

import br.com.gmontinny.application.patrimonio.MovimentacaoStore;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.Baixa;
import br.com.gmontinny.domain.patrimonio.Transferencia;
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
public class JpaMovimentacaoStore implements MovimentacaoStore {

    private final EntityManager em;
    private volatile Boolean postgresCache;

    public JpaMovimentacaoStore(EntityManager em) {
        this.em = em;
    }

    private boolean isPostgreSql() {
        Boolean cached = postgresCache;
        if (cached != null) return cached;
        boolean pg = em.unwrap(org.hibernate.Session.class).doReturningWork(conn ->
                conn.getMetaData().getDatabaseProductName().toLowerCase().contains("postgresql"));
        postgresCache = pg;
        return pg;
    }

    private void syncTransferenciaGeom(Long id, CoordenadaGeografica origem, CoordenadaGeografica destino) {
        if (!isPostgreSql()) return;
        if (origem != null) {
            em.createNativeQuery(
                    "UPDATE transferencia_bem SET geom_origem = ST_SetSRID(ST_MakePoint(:lon, :lat), 4326) WHERE id = :id")
                    .setParameter("lon", origem.longitude())
                    .setParameter("lat", origem.latitude())
                    .setParameter("id", id)
                    .executeUpdate();
        }
        if (destino != null) {
            em.createNativeQuery(
                    "UPDATE transferencia_bem SET geom_destino = ST_SetSRID(ST_MakePoint(:lon, :lat), 4326) WHERE id = :id")
                    .setParameter("lon", destino.longitude())
                    .setParameter("lat", destino.latitude())
                    .setParameter("id", id)
                    .executeUpdate();
        }
    }

    // --- Transferencia ---

    @Override
    public void saveTransferencia(Transferencia t) {
        var e = new TransferenciaEntity();
        copyToEntity(t, e);
        em.persist(e);
        em.flush();
        syncTransferenciaGeom(e.id, t.getCoordenadaOrigem(), t.getCoordenadaDestino());
    }

    @Override
    public void updateTransferencia(Transferencia t, int expectedVersion) {
        var e = em.find(TransferenciaEntity.class, t.getId());
        if (e == null) throw new IllegalArgumentException("transferência não encontrada");
        if (e.version != expectedVersion) throw new OptimisticLockException();
        e.situacao = t.getSituacao().name();
    }

    @Override
    public Optional<Transferencia> findTransferenciaById(Long id) {
        return Optional.ofNullable(em.find(TransferenciaEntity.class, id))
                .map(this::toDomainTransferencia);
    }

    @Override
    public List<Transferencia> findTransferenciasByBem(String bemId) {
        return em.createQuery(
                "select t from TransferenciaEntity t where t.bemId = :id order by t.data desc",
                TransferenciaEntity.class)
                .setParameter("id", bemId)
                .getResultList().stream().map(this::toDomainTransferencia).toList();
    }

    @Override
    public List<Transferencia> findAllTransferencias() {
        return em.createQuery(
                "select t from TransferenciaEntity t order by t.data desc, t.id desc",
                TransferenciaEntity.class)
                .getResultList().stream().map(this::toDomainTransferencia).toList();
    }

    // --- Baixa ---

    @Override
    public void saveBaixa(Baixa baixa) {
        var e = new BaixaEntity();
        e.bemId = baixa.getBemId();
        e.data = baixa.getData();
        e.hora = baixa.getHora();
        e.usuarioId = baixa.getUsuarioId();
        e.modalidade = baixa.getModalidade() != null ? baixa.getModalidade().name() : null;
        e.processoAdministrativo = baixa.getProcessoAdministrativo();
        e.laudoAta = baixa.getLaudoAta();
        e.valorContabilBaixado = baixa.getValorContabilBaixado();
        em.persist(e);
        em.flush();
    }

    @Override
    public boolean existsBaixaByBem(String bemId) {
        return !em.createQuery(
                "select 1 from BaixaEntity b where b.bemId = :id", Integer.class)
                .setParameter("id", bemId).setMaxResults(1).getResultList().isEmpty();
    }

    @Override
    public Optional<Baixa> findBaixaByBem(String bemId) {
        return em.createQuery(
                "select b from BaixaEntity b where b.bemId = :id", BaixaEntity.class)
                .setParameter("id", bemId).setMaxResults(1).getResultStream()
                .map(this::toDomainBaixa)
                .findFirst();
    }

    @Override
    public List<Baixa> findAllBaixas() {
        return em.createQuery(
                "select b from BaixaEntity b order by b.data desc, b.id desc", BaixaEntity.class)
                .getResultList().stream()
                .map(this::toDomainBaixa)
                .toList();
    }

    @Override
    public List<Baixa> findBaixasByUg(Long ugId) {
        return em.createQuery(
                "select bx from BaixaEntity bx" +
                " join BemPatrimonialEntity b on b.id = bx.bemId" +
                " where b.unidadeGestoraId = :ugId",
                BaixaEntity.class)
                .setParameter("ugId", ugId).getResultList().stream()
                .map(this::toDomainBaixa)
                .toList();
    }

    private void copyToEntity(Transferencia t, TransferenciaEntity e) {
        e.bemId = t.getBemId();
        e.localOrigemId = t.getLocalOrigemId();
        e.localDestinoId = t.getLocalDestinoId();
        e.data = t.getData();
        e.usuarioId = t.getUsuarioId();
        e.motivo = t.getMotivo();
        e.situacao = t.getSituacao().name();
        if (t.getCoordenadaOrigem() != null) {
            e.coordenadaOrigemLat = t.getCoordenadaOrigem().latitude();
            e.coordenadaOrigemLon = t.getCoordenadaOrigem().longitude();
        }
        if (t.getCoordenadaDestino() != null) {
            e.coordenadaDestinoLat = t.getCoordenadaDestino().latitude();
            e.coordenadaDestinoLon = t.getCoordenadaDestino().longitude();
        }
    }

    private Transferencia toDomainTransferencia(TransferenciaEntity e) {
        var origem = (e.coordenadaOrigemLat != null && e.coordenadaOrigemLon != null)
                ? new CoordenadaGeografica(e.coordenadaOrigemLat, e.coordenadaOrigemLon) : null;
        var destino = (e.coordenadaDestinoLat != null && e.coordenadaDestinoLon != null)
                ? new CoordenadaGeografica(e.coordenadaDestinoLat, e.coordenadaDestinoLon) : null;
        var situacao = e.situacao != null
                ? Transferencia.Situacao.valueOf(e.situacao) : Transferencia.Situacao.RECEBIDA;
        return new Transferencia(e.id, (int) e.version, e.bemId,
                e.localOrigemId, e.localDestinoId, origem, destino, e.data, e.usuarioId,
                e.motivo, situacao);
    }

    private Baixa toDomainBaixa(BaixaEntity e) {
        return new Baixa(e.id, (int) e.version, e.bemId, e.data, e.hora, e.usuarioId,
                e.modalidade != null ? Baixa.Modalidade.valueOf(e.modalidade) : null,
                e.processoAdministrativo, e.laudoAta, e.valorContabilBaixado);
    }
}
