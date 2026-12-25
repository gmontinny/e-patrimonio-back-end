package br.com.gmontinny.infrastructure.persistence.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.Baixa;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import br.com.gmontinny.domain.patrimonio.ParametroDepreciacao;
import br.com.gmontinny.domain.patrimonio.Transferencia;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

@Repository
@Transactional
public class JpaPatrimonioStore implements PatrimonioStore {

    private final EntityManager em;

    public JpaPatrimonioStore(EntityManager em) { this.em = em; }

    @Override
    public Optional<BemPatrimonial> findBem(String id) {
        return Optional.ofNullable(em.find(BemPatrimonialEntity.class, id)).map(this::toDomain);
    }

    @Override
    public List<BemPatrimonial> findAllBens() {
        return em.createQuery("select b from BemPatrimonialEntity b", BemPatrimonialEntity.class)
                .getResultList().stream().map(this::toDomain).toList();
    }

    @Override
    public boolean existsBem(String id) {
        return em.find(BemPatrimonialEntity.class, id) != null;
    }

    @Override
    public boolean existsSerial(String serial) {
        if (serial == null || serial.isBlank()) return false;
        return !em.createQuery(
                "select 1 from BemPatrimonialEntity b where b.serial = :s", Integer.class)
                .setParameter("s", serial).setMaxResults(1).getResultList().isEmpty();
    }

    @Override
    public void saveBem(BemPatrimonial bem) {
        var e = new BemPatrimonialEntity();
        copyToEntity(bem, e);
        em.persist(e);
        em.flush();
    }

    @Override
    public void updateBem(BemPatrimonial bem, int expectedVersion) {
        var e = require(em.find(BemPatrimonialEntity.class, bem.getId()));
        if (e.version != expectedVersion) throw new OptimisticLockException();
        copyToEntity(bem, e);
    }

    @Override
    public void deleteBem(String id, int expectedVersion) {
        var e = require(em.find(BemPatrimonialEntity.class, id));
        if (e.version != expectedVersion) throw new OptimisticLockException();
        em.remove(e);
    }

    @Override
    public void saveTransferencia(Transferencia t) {
        var e = new TransferenciaEntity();
        e.bemId = t.getBemId();
        e.localOrigemId = t.getLocalOrigemId();
        e.localDestinoId = t.getLocalDestinoId();
        e.data = t.getData();
        e.usuarioId = t.getUsuarioId();
        if (t.getCoordenadaOrigem() != null) {
            e.coordenadaOrigemLat = t.getCoordenadaOrigem().latitude();
            e.coordenadaOrigemLon = t.getCoordenadaOrigem().longitude();
        }
        if (t.getCoordenadaDestino() != null) {
            e.coordenadaDestinoLat = t.getCoordenadaDestino().latitude();
            e.coordenadaDestinoLon = t.getCoordenadaDestino().longitude();
        }
        em.persist(e);
        em.flush();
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
    public void saveBaixa(Baixa baixa) {
        var e = new BaixaEntity();
        e.bemId = baixa.getBemId();
        e.data = baixa.getData();
        e.hora = baixa.getHora();
        e.usuarioId = baixa.getUsuarioId();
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
    public java.util.Optional<Baixa> findBaixaByBem(String bemId) {
        return em.createQuery(
                "select b from BaixaEntity b where b.bemId = :id", BaixaEntity.class)
                .setParameter("id", bemId).setMaxResults(1).getResultStream()
                .map(e -> new Baixa(e.id, (int) e.version, e.bemId, e.data, e.hora, e.usuarioId))
                .findFirst();
    }

    @Override
    public void saveParametroDepreciacao(ParametroDepreciacao p) {
        var e = new ParametroDepreciacaoEntity();
        copyToEntity(p, e);
        em.persist(e);
        em.flush();
    }

    @Override
    public void updateParametroDepreciacao(ParametroDepreciacao p, int expectedVersion) {
        var e = em.createQuery(
                "select p from ParametroDepreciacaoEntity p where p.bemId = :id",
                ParametroDepreciacaoEntity.class)
                .setParameter("id", p.getBemId()).setMaxResults(1)
                .getResultStream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("parâmetro não encontrado"));
        if (e.version != expectedVersion) throw new OptimisticLockException();
        copyToEntity(p, e);
    }

    @Override
    public Optional<ParametroDepreciacao> findParametroDepreciacao(String bemId) {
        return em.createQuery(
                "select p from ParametroDepreciacaoEntity p where p.bemId = :id",
                ParametroDepreciacaoEntity.class)
                .setParameter("id", bemId).setMaxResults(1).getResultStream()
                .map(e -> new ParametroDepreciacao(e.id, (int) e.version, e.bemId,
                        e.valorAquisicao, e.valorResidual, e.vidaUtilMeses,
                        YearMonth.parse(e.inicioDepreciacao)))
                .findFirst();
    }

    @Override
    public void saveLancamento(LancamentoDepreciacao l) {
        var e = new LancamentoDepreciacaoEntity();
        e.bemId = l.getBemId();
        e.competencia = l.getCompetencia().toString();
        e.valorDepreciadoPeriodo = l.getValorDepreciadoPeriodo();
        e.depreciacaoAcumulada = l.getDepreciacaoAcumulada();
        e.valorContabilLiquido = l.getValorContabilLiquido();
        em.persist(e);
        em.flush();
    }

    @Override
    public boolean existsLancamento(String bemId, String competencia) {
        return !em.createQuery(
                "select 1 from LancamentoDepreciacaoEntity l where l.bemId = :id and l.competencia = :c",
                Integer.class)
                .setParameter("id", bemId).setParameter("c", competencia)
                .setMaxResults(1).getResultList().isEmpty();
    }

    @Override
    public List<LancamentoDepreciacao> findLancamentosByBem(String bemId) {
        return em.createQuery(
                "select l from LancamentoDepreciacaoEntity l where l.bemId = :id order by l.competencia asc",
                LancamentoDepreciacaoEntity.class)
                .setParameter("id", bemId).getResultList().stream()
                .map(e -> LancamentoDepreciacao.reconstituir(e.id, (int) e.version, e.bemId,
                        YearMonth.parse(e.competencia), e.valorDepreciadoPeriodo,
                        e.depreciacaoAcumulada, e.valorContabilLiquido))
                .toList();
    }

    private void copyToEntity(ParametroDepreciacao p, ParametroDepreciacaoEntity e) {
        e.bemId = p.getBemId();
        e.valorAquisicao = p.getValorAquisicao();
        e.valorResidual = p.getValorResidual();
        e.vidaUtilMeses = p.getVidaUtilMeses();
        e.inicioDepreciacao = p.getInicioDepreciacao().toString();
    }

    private Transferencia toDomainTransferencia(TransferenciaEntity e) {
        var origem = (e.coordenadaOrigemLat != null && e.coordenadaOrigemLon != null)
                ? new CoordenadaGeografica(e.coordenadaOrigemLat, e.coordenadaOrigemLon) : null;
        var destino = (e.coordenadaDestinoLat != null && e.coordenadaDestinoLon != null)
                ? new CoordenadaGeografica(e.coordenadaDestinoLat, e.coordenadaDestinoLon) : null;
        return new Transferencia(e.id, (int) e.version, e.bemId,
                e.localOrigemId, e.localDestinoId, origem, destino, e.data, e.usuarioId);
    }

    private BemPatrimonial toDomain(BemPatrimonialEntity e) {
        var coord = (e.coordenadaLat != null && e.coordenadaLon != null)
                ? new CoordenadaGeografica(e.coordenadaLat, e.coordenadaLon) : null;
        return new BemPatrimonial(e.id, (int) e.version, e.serial,
                BemPatrimonial.Situacao.valueOf(e.situacao),
                e.statusBaixa, e.observacao, e.imagem,
                e.materialId, e.modeloId, e.fornecedorId, e.localId, coord);
    }

    private void copyToEntity(BemPatrimonial b, BemPatrimonialEntity e) {
        e.id = b.getId();
        e.serial = b.getSerial();
        e.situacao = b.getSituacao().name();
        e.statusBaixa = b.isStatusBaixa();
        e.observacao = b.getObservacao();
        e.imagem = b.getImagem();
        e.materialId = b.getMaterialId();
        e.modeloId = b.getModeloId();
        e.fornecedorId = b.getFornecedorId();
        e.localId = b.getLocalId();
        if (b.getCoordenada() != null) {
            e.coordenadaLat = b.getCoordenada().latitude();
            e.coordenadaLon = b.getCoordenada().longitude();
        } else {
            e.coordenadaLat = null;
            e.coordenadaLon = null;
        }
    }

    private static BemPatrimonialEntity require(BemPatrimonialEntity e) {
        if (e == null) throw new IllegalArgumentException("bem patrimonial não encontrado");
        return e;
    }
}
