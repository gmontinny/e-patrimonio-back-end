package br.com.gmontinny.infrastructure.persistence.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.*;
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

    // --- BemPatrimonial ---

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

    // --- Transferencia ---

    @Override
    public void saveTransferencia(Transferencia t) {
        var e = new TransferenciaEntity();
        copyToEntity(t, e);
        em.persist(e);
        em.flush();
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
                .map(e -> new Baixa(e.id, (int) e.version, e.bemId, e.data, e.hora, e.usuarioId,
                        e.modalidade != null ? Baixa.Modalidade.valueOf(e.modalidade) : null,
                        e.processoAdministrativo, e.laudoAta, e.valorContabilBaixado))
                .findFirst();
    }

    @Override
    public List<Baixa> findAllBaixas() {
        return em.createQuery(
                "select b from BaixaEntity b order by b.data desc, b.id desc", BaixaEntity.class)
                .getResultList().stream()
                .map(e -> new Baixa(e.id, (int) e.version, e.bemId, e.data, e.hora, e.usuarioId,
                        e.modalidade != null ? Baixa.Modalidade.valueOf(e.modalidade) : null,
                        e.processoAdministrativo, e.laudoAta, e.valorContabilBaixado))
                .toList();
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
                .map(e -> new ParametroDepreciacao(e.id, (int) e.version, e.bemId,
                        e.valorAquisicao, e.valorResidual, e.vidaUtilMeses,
                        YearMonth.parse(e.inicioDepreciacao)))
                .findFirst();
    }

    @Override
    public List<ParametroDepreciacao> findAllParametrosDepreciacao() {
        return em.createQuery(
                "select p from ParametroDepreciacaoEntity p",
                ParametroDepreciacaoEntity.class)
                .getResultList().stream()
                .map(e -> new ParametroDepreciacao(e.id, (int) e.version, e.bemId,
                        e.valorAquisicao, e.valorResidual, e.vidaUtilMeses,
                        YearMonth.parse(e.inicioDepreciacao)))
                .toList();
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

    @Override
    public List<LancamentoDepreciacao> findLancamentosByUgCompetencia(Long ugId, String competencia) {
        return em.createQuery(
                "select l from LancamentoDepreciacaoEntity l" +
                " join BemPatrimonialEntity b on b.id = l.bemId" +
                " where b.unidadeGestoraId = :ugId and l.competencia = :comp order by l.bemId asc",
                LancamentoDepreciacaoEntity.class)
                .setParameter("ugId", ugId).setParameter("comp", competencia)
                .getResultList().stream()
                .map(e -> LancamentoDepreciacao.reconstituir(e.id, (int) e.version, e.bemId,
                        YearMonth.parse(e.competencia), e.valorDepreciadoPeriodo,
                        e.depreciacaoAcumulada, e.valorContabilLiquido))
                .toList();
    }

    @Override
    public List<LancamentoDepreciacao> findAllLancamentosDepreciacao() {
        return em.createQuery(
                "select l from LancamentoDepreciacaoEntity l order by l.competencia asc, l.bemId asc",
                LancamentoDepreciacaoEntity.class)
                .getResultList().stream()
                .map(e -> LancamentoDepreciacao.reconstituir(e.id, (int) e.version, e.bemId,
                        YearMonth.parse(e.competencia), e.valorDepreciadoPeriodo,
                        e.depreciacaoAcumulada, e.valorContabilLiquido))
                .toList();
    }

    @Override
    public List<BemPatrimonial> findBensByUg(Long ugId) {
        return em.createQuery(
                "select b from BemPatrimonialEntity b where b.unidadeGestoraId = :ugId",
                BemPatrimonialEntity.class)
                .setParameter("ugId", ugId).getResultList().stream()
                .map(this::toDomain).toList();
    }

    @Override
    public List<Baixa> findBaixasByUg(Long ugId) {
        return em.createQuery(
                "select bx from BaixaEntity bx" +
                " join BemPatrimonialEntity b on b.id = bx.bemId" +
                " where b.unidadeGestoraId = :ugId",
                BaixaEntity.class)
                .setParameter("ugId", ugId).getResultList().stream()
                .map(e -> new Baixa(e.id, (int) e.version, e.bemId, e.data, e.hora, e.usuarioId,
                        e.modalidade != null ? Baixa.Modalidade.valueOf(e.modalidade) : null,
                        e.processoAdministrativo, e.laudoAta, e.valorContabilBaixado))
                .toList();
    }

    // --- Ente ---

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
        return new Ente(e.id, (int) e.version, e.nome, e.uf, e.codigoIbge,
                Ente.Esfera.valueOf(e.esfera), e.cnpj);
    }

    @Override
    public Optional<Ente> findEnte(Long id) {
        return Optional.ofNullable(em.find(EnteEntity.class, id))
                .map(e -> new Ente(e.id, (int) e.version, e.nome, e.uf, e.codigoIbge,
                        Ente.Esfera.valueOf(e.esfera), e.cnpj));
    }

    @Override
    public List<Ente> findAllEntes() {
        return em.createQuery("select e from EnteEntity e", EnteEntity.class)
                .getResultList().stream()
                .map(e -> new Ente(e.id, (int) e.version, e.nome, e.uf, e.codigoIbge,
                        Ente.Esfera.valueOf(e.esfera), e.cnpj))
                .toList();
    }

    // --- UnidadeGestora ---

    @Override
    public UnidadeGestora saveUnidadeGestora(UnidadeGestora ug) {
        var e = new UnidadeGestoraEntity();
        e.enteId = ug.getEnteId();
        e.codigo = ug.getCodigo();
        e.nome = ug.getNome();
        em.persist(e);
        em.flush();
        return new UnidadeGestora(e.id, (int) e.version, e.enteId, e.codigo, e.nome);
    }

    @Override
    public Optional<UnidadeGestora> findUnidadeGestora(Long id) {
        return Optional.ofNullable(em.find(UnidadeGestoraEntity.class, id))
                .map(e -> new UnidadeGestora(e.id, (int) e.version, e.enteId, e.codigo, e.nome));
    }

    @Override
    public List<UnidadeGestora> findUnidadesGestorasByEnte(Long enteId) {
        return em.createQuery(
                "select u from UnidadeGestoraEntity u where u.enteId = :id",
                UnidadeGestoraEntity.class)
                .setParameter("id", enteId).getResultList().stream()
                .map(e -> new UnidadeGestora(e.id, (int) e.version, e.enteId, e.codigo, e.nome))
                .toList();
    }

    @Override
    public List<UnidadeGestora> findAllUnidadesGestoras() {
        return em.createQuery("select u from UnidadeGestoraEntity u", UnidadeGestoraEntity.class)
                .getResultList().stream()
                .map(e -> new UnidadeGestora(e.id, (int) e.version, e.enteId, e.codigo, e.nome))
                .toList();
    }

    // --- TermoResponsabilidade ---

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

    // --- InventarioAnual ---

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
        return new InventarioAnual(e.id, (int) e.version, e.unidadeGestoraId, e.exercicio,
                e.numeroPortaria, InventarioAnual.Situacao.valueOf(e.situacao),
                e.dataInicio, e.dataEncerramento);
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
        return Optional.ofNullable(em.find(InventarioAnualEntity.class, id))
                .map(e -> new InventarioAnual(e.id, (int) e.version, e.unidadeGestoraId,
                        e.exercicio, e.numeroPortaria,
                        InventarioAnual.Situacao.valueOf(e.situacao),
                        e.dataInicio, e.dataEncerramento));
    }

    @Override
    public Optional<InventarioAnual> findInventarioByUgExercicio(Long ugId, int exercicio) {
        return em.createQuery(
                "select i from InventarioAnualEntity i where i.unidadeGestoraId = :ug and i.exercicio = :ex",
                InventarioAnualEntity.class)
                .setParameter("ug", ugId).setParameter("ex", exercicio)
                .setMaxResults(1).getResultStream()
                .map(e -> new InventarioAnual(e.id, (int) e.version, e.unidadeGestoraId,
                        e.exercicio, e.numeroPortaria,
                        InventarioAnual.Situacao.valueOf(e.situacao),
                        e.dataInicio, e.dataEncerramento))
                .findFirst();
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

    // --- Mapeamentos privados ---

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
        var situacao = e.situacao != null
                ? Transferencia.Situacao.valueOf(e.situacao) : Transferencia.Situacao.RECEBIDA;
        return new Transferencia(e.id, (int) e.version, e.bemId,
                e.localOrigemId, e.localDestinoId, origem, destino, e.data, e.usuarioId,
                e.motivo, situacao);
    }

    private TermoResponsabilidade toDomainTermo(TermoResponsabilidadeEntity e) {
        return new TermoResponsabilidade(e.id, (int) e.version, e.bemId, e.guardiaoUserId,
                e.dataEmissao, TermoResponsabilidade.Situacao.valueOf(e.situacao),
                e.dataEncerramento);
    }

    private BemPatrimonial toDomain(BemPatrimonialEntity e) {
        var coord = (e.coordenadaLat != null && e.coordenadaLon != null)
                ? new CoordenadaGeografica(e.coordenadaLat, e.coordenadaLon) : null;
        return new BemPatrimonial(e.id, (int) e.version, e.serial,
                BemPatrimonial.Situacao.valueOf(e.situacao),
                e.statusBaixa, e.observacao, e.imagem,
                e.materialId, e.modeloId, e.fornecedorId, e.localId, coord,
                e.unidadeGestoraId, e.contaPcasp,
                e.tipoIncorporacao != null ? BemPatrimonial.TipoIncorporacao.valueOf(e.tipoIncorporacao) : null,
                e.dataAquisicao, e.numeroEmpenho, e.notaFiscal, e.processoAdministrativo,
                e.estadoConservacao != null ? BemPatrimonial.EstadoConservacao.valueOf(e.estadoConservacao) : null,
                e.depreciavel);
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
        e.unidadeGestoraId = b.getUnidadeGestoraId();
        e.contaPcasp = b.getContaPcasp();
        e.tipoIncorporacao = b.getTipoIncorporacao() != null ? b.getTipoIncorporacao().name() : null;
        e.dataAquisicao = b.getDataAquisicao();
        e.numeroEmpenho = b.getNumeroEmpenho();
        e.notaFiscal = b.getNotaFiscal();
        e.processoAdministrativo = b.getProcessoAdministrativo();
        e.estadoConservacao = b.getEstadoConservacao() != null ? b.getEstadoConservacao().name() : null;
        e.classificacaoInservibilidade = b.getClassificacaoInservibilidade() != null
                ? b.getClassificacaoInservibilidade().name() : null;
        e.depreciavel = b.isDepreciavel();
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

    // --- Fase 14: Mídia e Anexos ---

    @Override
    @Transactional
    public void updateBemImagem(String bemId, String imagemKey) {
        var e = require(em.find(BemPatrimonialEntity.class, bemId));
        e.imagem = imagemKey;
    }

    @Override
    @Transactional
    public br.com.gmontinny.domain.patrimonio.BemAnexo saveAnexo(br.com.gmontinny.domain.patrimonio.BemAnexo anexo) {
        var e = new BemAnexoEntity();
        e.setBemId(anexo.getBemId());
        e.setTipoAnexo(anexo.getTipoAnexo().name());
        e.setDescricao(anexo.getDescricao());
        e.setObjectKey(anexo.getObjectKey());
        e.setNomeOriginal(anexo.getNomeOriginal());
        e.setContentType(anexo.getContentType());
        e.setTamanhoBytes(anexo.getTamanhoBytes());
        e.setSha256(anexo.getSha256());
        e.setUploadedBy(anexo.getUploadedBy());
        e.setUploadedAt(anexo.getUploadedAt());
        em.persist(e);
        em.flush();
        return toDomainAnexo(e);
    }

    @Override
    public Optional<br.com.gmontinny.domain.patrimonio.BemAnexo> findAnexo(Long anexoId) {
        return Optional.ofNullable(em.find(BemAnexoEntity.class, anexoId))
                .map(this::toDomainAnexo);
    }

    @Override
    public List<br.com.gmontinny.domain.patrimonio.BemAnexo> findAnexosByBem(String bemId) {
        return em.createQuery(
                "select a from BemAnexoEntity a where a.bemId = :bemId order by a.uploadedAt asc, a.id asc",
                BemAnexoEntity.class)
                .setParameter("bemId", bemId)
                .getResultList().stream()
                .map(this::toDomainAnexo)
                .toList();
    }

    @Override
    @Transactional
    public void deleteAnexo(Long anexoId, int expectedVersion) {
        var e = em.find(BemAnexoEntity.class, anexoId);
        if (e == null) throw new IllegalArgumentException("anexo não encontrado");
        if (e.getVersion() != expectedVersion) throw new OptimisticLockException();
        em.remove(e);
    }

    @Override
    public boolean existsAnexoByBemAndTipo(String bemId, br.com.gmontinny.domain.patrimonio.BemAnexo.TipoAnexo tipo) {
        Long count = em.createQuery(
                "select count(a) from BemAnexoEntity a where a.bemId = :bemId and a.tipoAnexo = :tipo",
                Long.class)
                .setParameter("bemId", bemId)
                .setParameter("tipo", tipo.name())
                .getSingleResult();
        return count != null && count > 0;
    }

    private br.com.gmontinny.domain.patrimonio.BemAnexo toDomainAnexo(BemAnexoEntity e) {
        return new br.com.gmontinny.domain.patrimonio.BemAnexo(
                e.getId(), (int) e.getVersion(), e.getBemId(),
                br.com.gmontinny.domain.patrimonio.BemAnexo.TipoAnexo.valueOf(e.getTipoAnexo()),
                e.getDescricao(), e.getObjectKey(), e.getNomeOriginal(),
                e.getContentType(), e.getTamanhoBytes(), e.getSha256(),
                e.getUploadedBy(), e.getUploadedAt());
    }
}
