package br.com.gmontinny.infrastructure.persistence.patrimonio;

import br.com.gmontinny.application.patrimonio.DepreciacaoStore;
import br.com.gmontinny.domain.patrimonio.AjusteValorContabil;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import br.com.gmontinny.domain.patrimonio.ParametroDepreciacao;
import br.com.gmontinny.domain.patrimonio.TabelaDepreciacaoPadrao;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

@Repository
@Primary
@Transactional
public class JpaDepreciacaoStore implements DepreciacaoStore {

    private final EntityManager em;

    public JpaDepreciacaoStore(EntityManager em) {
        this.em = em;
    }

    // --- ParametroDepreciacao ---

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
                .map(this::toDomainParametro)
                .findFirst();
    }

    @Override
    public List<ParametroDepreciacao> findAllParametrosDepreciacao() {
        return em.createQuery("select p from ParametroDepreciacaoEntity p", ParametroDepreciacaoEntity.class)
                .getResultList().stream()
                .map(this::toDomainParametro)
                .toList();
    }

    // --- LancamentoDepreciacao ---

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
                .map(this::toDomainLancamento)
                .toList();
    }

    @Override
    public List<LancamentoDepreciacao> findLancamentosByUgCompetencia(Long ugId, String competencia) {
        return em.createQuery(
                "select l from LancamentoDepreciacaoEntity l" +
                " join BemPatrimonialEntity b on b.id = l.bemId" +
                " where b.unidadeGestoraId = :ugId and l.competencia = :comp order by l.bemId asc",
                LancamentoDepreciacaoEntity.class)
                .setParameter("ugId", ugId).setParameter("comp", competencia)
                .getResultList().stream()
                .map(this::toDomainLancamento)
                .toList();
    }

    @Override
    public List<LancamentoDepreciacao> findAllLancamentosDepreciacao() {
        return em.createQuery(
                "select l from LancamentoDepreciacaoEntity l order by l.competencia asc, l.bemId asc",
                LancamentoDepreciacaoEntity.class)
                .getResultList().stream()
                .map(this::toDomainLancamento)
                .toList();
    }

    // --- TabelaDepreciacaoPadrao ---

    @Override
    public TabelaDepreciacaoPadrao saveTabelaDepreciacao(TabelaDepreciacaoPadrao t) {
        var e = new TabelaDepreciacaoPadraoEntity();
        e.setEnteId(t.getEnteId());
        e.setContaPcasp(t.getContaPcasp());
        e.setVidaUtilMeses(t.getVidaUtilMeses());
        e.setPercentualResidual(t.getPercentualResidual());
        e.setDepreciavel(t.isDepreciavel());
        em.persist(e);
        em.flush();
        return toDomainTabelaDep(e);
    }

    @Override
    public TabelaDepreciacaoPadrao updateTabelaDepreciacao(TabelaDepreciacaoPadrao t, int expectedVersion) {
        var e = em.find(TabelaDepreciacaoPadraoEntity.class, t.getId());
        if (e == null) throw new IllegalArgumentException("parâmetro padrão de depreciação não encontrado");
        if (e.getVersion() != expectedVersion) throw new OptimisticLockException();
        e.setVidaUtilMeses(t.getVidaUtilMeses());
        e.setPercentualResidual(t.getPercentualResidual());
        e.setDepreciavel(t.isDepreciavel());
        em.flush();
        return toDomainTabelaDep(e);
    }

    @Override
    public Optional<TabelaDepreciacaoPadrao> findTabelaDepreciacao(Long enteId, String contaPcasp) {
        return em.createQuery(
                "select t from TabelaDepreciacaoPadraoEntity t where t.enteId = :enteId and t.contaPcasp = :pcasp",
                TabelaDepreciacaoPadraoEntity.class)
                .setParameter("enteId", enteId)
                .setParameter("pcasp", contaPcasp)
                .getResultStream().findFirst().map(this::toDomainTabelaDep);
    }

    @Override
    public List<TabelaDepreciacaoPadrao> findAllTabelasDepreciacao(Long enteId) {
        if (enteId != null) {
            return em.createQuery(
                    "select t from TabelaDepreciacaoPadraoEntity t where t.enteId = :enteId order by t.contaPcasp asc",
                    TabelaDepreciacaoPadraoEntity.class)
                    .setParameter("enteId", enteId)
                    .getResultList().stream().map(this::toDomainTabelaDep).toList();
        }
        return em.createQuery(
                "select t from TabelaDepreciacaoPadraoEntity t order by t.enteId asc, t.contaPcasp asc",
                TabelaDepreciacaoPadraoEntity.class)
                .getResultList().stream().map(this::toDomainTabelaDep).toList();
    }

    // --- AjusteValorContabil ---

    @Override
    public AjusteValorContabil saveAjusteValor(AjusteValorContabil a) {
        var e = new AjusteValorContabilEntity();
        e.setBemId(a.getBemId());
        e.setTipo(a.getTipo().name());
        e.setDataEvento(a.getDataEvento());
        e.setValorContabilAnterior(a.getValorContabilAnterior());
        e.setValorNovo(a.getValorNovo());
        e.setDiferenca(a.getDiferenca());
        e.setNovaVidaUtilMeses(a.getNovaVidaUtilMeses());
        e.setNovoValorResidual(a.getNovoValorResidual());
        e.setProcessoAdministrativo(a.getProcessoAdministrativo());
        e.setLaudoAvaliacao(a.getLaudoAvaliacao());
        e.setResponsavelTecnico(a.getResponsavelTecnico());
        e.setUsuarioId(a.getUsuarioId());
        e.setCriadoEm(a.getCriadoEm());
        em.persist(e);
        em.flush();
        return toDomainAjuste(e);
    }

    @Override
    public List<AjusteValorContabil> findAjustesByBem(String bemId) {
        return em.createQuery(
                "select a from AjusteValorContabilEntity a where a.bemId = :bemId order by a.dataEvento asc, a.id asc",
                AjusteValorContabilEntity.class)
                .setParameter("bemId", bemId)
                .getResultList().stream().map(this::toDomainAjuste).toList();
    }

    @Override
    public List<AjusteValorContabil> findAllAjustesValor() {
        return em.createQuery(
                "select a from AjusteValorContabilEntity a order by a.dataEvento asc, a.id asc",
                AjusteValorContabilEntity.class)
                .getResultList().stream().map(this::toDomainAjuste).toList();
    }

    private void copyToEntity(ParametroDepreciacao p, ParametroDepreciacaoEntity e) {
        e.bemId = p.getBemId();
        e.valorAquisicao = p.getValorAquisicao();
        e.valorResidual = p.getValorResidual();
        e.vidaUtilMeses = p.getVidaUtilMeses();
        e.inicioDepreciacao = p.getInicioDepreciacao().toString();
    }

    private ParametroDepreciacao toDomainParametro(ParametroDepreciacaoEntity e) {
        return new ParametroDepreciacao(e.id, (int) e.version, e.bemId,
                e.valorAquisicao, e.valorResidual, e.vidaUtilMeses,
                YearMonth.parse(e.inicioDepreciacao));
    }

    private LancamentoDepreciacao toDomainLancamento(LancamentoDepreciacaoEntity e) {
        return LancamentoDepreciacao.reconstituir(e.id, (int) e.version, e.bemId,
                YearMonth.parse(e.competencia), e.valorDepreciadoPeriodo,
                e.depreciacaoAcumulada, e.valorContabilLiquido);
    }

    private TabelaDepreciacaoPadrao toDomainTabelaDep(TabelaDepreciacaoPadraoEntity e) {
        return new TabelaDepreciacaoPadrao(e.getId(), (int) e.getVersion(), e.getEnteId(),
                e.getContaPcasp(), e.getVidaUtilMeses(), e.getPercentualResidual(), e.isDepreciavel());
    }

    private AjusteValorContabil toDomainAjuste(AjusteValorContabilEntity e) {
        return new AjusteValorContabil(e.getId(), (int) e.getVersion(), e.getBemId(),
                AjusteValorContabil.Tipo.valueOf(e.getTipo()), e.getDataEvento(),
                e.getValorContabilAnterior(), e.getValorNovo(), e.getDiferenca(),
                e.getNovaVidaUtilMeses(), e.getNovoValorResidual(),
                e.getProcessoAdministrativo(), e.getLaudoAvaliacao(),
                e.getResponsavelTecnico(), e.getUsuarioId(), e.getCriadoEm());
    }
}
