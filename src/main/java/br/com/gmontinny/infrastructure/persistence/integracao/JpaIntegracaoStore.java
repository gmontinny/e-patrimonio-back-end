package br.com.gmontinny.infrastructure.persistence.integracao;

import br.com.gmontinny.application.integracao.IntegracaoStore;
import br.com.gmontinny.domain.integracao.MapeamentoDominioTce;
import br.com.gmontinny.domain.integracao.RemessaTce;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class JpaIntegracaoStore implements IntegracaoStore {

    private final RemessaTceRepository remessaRepo;
    private final MapeamentoDominioTceRepository mapeamentoRepo;

    public JpaIntegracaoStore(RemessaTceRepository remessaRepo,
                               MapeamentoDominioTceRepository mapeamentoRepo) {
        this.remessaRepo = remessaRepo;
        this.mapeamentoRepo = mapeamentoRepo;
    }

    // --- RemessaTce ---

    @Override
    public RemessaTce saveRemessa(RemessaTce remessa) {
        var e = toEntity(remessa);
        remessaRepo.save(e);
        return toDomain(e);
    }

    @Override
    public void updateRemessa(RemessaTce remessa, int expectedVersion) {
        var e = remessaRepo.findById(remessa.getId())
                .orElseThrow(() -> new IllegalStateException("remessa não encontrada"));
        e.status = remessa.getStatus().name();
        e.hashSha256 = remessa.getHashSha256();
        e.protocolo = remessa.getProtocolo();
        remessaRepo.save(e);
    }

    @Override
    public Optional<RemessaTce> findRemessa(Long id) {
        return remessaRepo.findById(id).map(this::toDomain);
    }

    @Override
    public List<RemessaTce> findRemessasByEnte(Long enteId) {
        return remessaRepo.findByEnteId(enteId).stream().map(this::toDomain).toList();
    }

    @Override
    public List<RemessaTce> findAllRemessas() {
        return remessaRepo.findAll().stream().map(this::toDomain).toList();
    }

    // --- MapeamentoDominioTce ---

    @Override
    public void saveMapeamento(MapeamentoDominioTce m) {
        createMapeamento(m);
    }

    @Override
    public MapeamentoDominioTce createMapeamento(MapeamentoDominioTce m) {
        var e = new MapeamentoDominioTceEntity();
        e.tceCodigo = m.getTceCodigo();
        e.layoutVersao = m.getLayoutVersao();
        e.enumInterno = m.getEnumInterno();
        e.codigoTce = m.getCodigoTce();
        e.descricao = m.getDescricao();
        var saved = mapeamentoRepo.saveAndFlush(e);
        return toDomain(saved);
    }

    @Override
    public MapeamentoDominioTce updateMapeamento(Long id, String codigoTce, String descricao, int expectedVersion) {
        var e = mapeamentoRepo.findById(id)
                .orElseThrow(() -> new br.com.gmontinny.application.patrimonio.PatrimonioService.RecursoNaoEncontrado(
                        "mapeamento TCE não encontrado: " + id));
        if (e.version != expectedVersion) {
            throw new jakarta.persistence.OptimisticLockException();
        }
        e.codigoTce = codigoTce.trim();
        e.descricao = descricao != null ? descricao.trim() : null;
        var saved = mapeamentoRepo.saveAndFlush(e);
        return toDomain(saved);
    }

    @Override
    public Optional<MapeamentoDominioTce> findMapeamentoById(Long id) {
        return mapeamentoRepo.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<MapeamentoDominioTce> findMapeamento(String tceCodigo, String layoutVersao, String enumInterno) {
        return mapeamentoRepo
                .findByTceCodigoAndLayoutVersaoAndEnumInterno(tceCodigo, layoutVersao, enumInterno)
                .map(this::toDomain);
    }

    @Override
    public List<MapeamentoDominioTce> findMapeamentosByLayout(String tceCodigo, String layoutVersao) {
        return mapeamentoRepo.findByTceCodigoAndLayoutVersao(tceCodigo, layoutVersao)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public List<MapeamentoDominioTce> findAllMapeamentos() {
        return mapeamentoRepo.findAll().stream().map(this::toDomain).toList();
    }

    // --- Mapeamento ---

    private RemessaTceEntity toEntity(RemessaTce r) {
        var e = new RemessaTceEntity();
        e.id = r.getId();
        e.enteId = r.getEnteId();
        e.unidadeGestoraId = r.getUnidadeGestoraId();
        e.tceCodigo = r.getTceCodigo();
        e.layoutVersao = r.getLayoutVersao();
        e.competencia = r.getCompetencia();
        e.tipoCarga = r.getTipoCarga().name();
        e.status = r.getStatus().name();
        e.geradoEm = r.getGeradoEm();
        e.hashSha256 = r.getHashSha256();
        e.protocolo = r.getProtocolo();
        e.remessaOrigemId = r.getRemessaOrigemId();
        e.conteudoArquivo = r.getConteudoArquivo();
        e.nomeArquivo = r.getNomeArquivo();
        e.contentType = r.getContentType();
        return e;
    }

    private RemessaTce toDomain(RemessaTceEntity e) {
        var r = new RemessaTce(e.id, (int) e.version, e.enteId, e.unidadeGestoraId,
                e.tceCodigo, e.layoutVersao, e.competencia,
                RemessaTce.TipoCarga.valueOf(e.tipoCarga),
                RemessaTce.Status.valueOf(e.status),
                e.geradoEm, e.hashSha256, e.protocolo, e.remessaOrigemId);
        if (e.conteudoArquivo != null) {
            r.marcarArquivo(e.conteudoArquivo, e.nomeArquivo, e.contentType);
        }
        return r;
    }

    private MapeamentoDominioTce toDomain(MapeamentoDominioTceEntity e) {
        return new MapeamentoDominioTce(e.id, (int) e.version,
                e.tceCodigo, e.layoutVersao, e.enumInterno, e.codigoTce, e.descricao);
    }
}
