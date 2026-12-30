package br.com.gmontinny.application.storage;

import br.com.gmontinny.application.identity.AccountService;
import br.com.gmontinny.application.identity.IdentityStore;
import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.application.relatorio.RelatorioGerado;
import br.com.gmontinny.domain.patrimonio.BemAnexo;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class MidiaService {

    private static final Logger log = LoggerFactory.getLogger(MidiaService.class);

    private final PatrimonioStore patrimonioStore;
    private final IdentityStore identityStore;
    private final ArquivoStoragePort storage;
    private final DossiePdfService dossiePdfService;

    public MidiaService(PatrimonioStore patrimonioStore,
                        IdentityStore identityStore,
                        ArquivoStoragePort storage,
                        DossiePdfService dossiePdfService) {
        this.patrimonioStore = patrimonioStore;
        this.identityStore = identityStore;
        this.storage = storage;
        this.dossiePdfService = dossiePdfService;
    }

    // =========================================================================
    // Foto Principal do Bem Patrimonial
    // =========================================================================

    @Auditable(operacao = "UPLOAD_FOTO_BEM", recurso = "patrimonio")
    public UploadFotoResult atualizarFotoBem(String bemId, byte[] bytes, String nomeOriginal) {
        BemPatrimonial bem = patrimonioStore.findBem(bemId)
                .orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        if (bem.isStatusBaixa()) {
            throw new IllegalStateException("Bem baixado não pode ter a foto principal alterada.");
        }

        MidiaValidator.ArquivoValidado validado = MidiaValidator.validarFoto(bytes);
        String oldKey = bem.getImagem();
        String newKey = "bens/" + MidiaValidator.sanitizarSegmentoChave(bemId)
                + "/foto-" + UUID.randomUUID() + "." + validado.extensao();

        storage.putObject(newKey, bytes, validado.contentType());
        try {
            patrimonioStore.updateBemImagem(bemId, newKey);
        } catch (RuntimeException e) {
            safeDeleteObject(newKey);
            throw e;
        }

        if (oldKey != null && !oldKey.isBlank() && !oldKey.equals(newKey)) {
            safeDeleteObject(oldKey);
        }

        BemPatrimonial atualizado = patrimonioStore.findBem(bemId)
                .orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        return new UploadFotoResult(atualizado, newKey, validado.contentType(), validado.tamanhoBytes(), validado.sha256());
    }

    public ArquivoStoragePort.StoredObject obterFotoBem(String bemId) {
        BemPatrimonial bem = patrimonioStore.findBem(bemId)
                .orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        if (bem.getImagem() == null || bem.getImagem().isBlank()) {
            throw new PatrimonioService.RecursoNaoEncontrado("Bem '" + bemId + "' não possui foto cadastrada.");
        }
        return storage.getObject(bem.getImagem())
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado(
                        "Arquivo de foto não encontrado no storage para o bem '" + bemId + "'."));
    }

    @Auditable(operacao = "REMOVER_FOTO_BEM", recurso = "patrimonio")
    public void removerFotoBem(String bemId) {
        BemPatrimonial bem = patrimonioStore.findBem(bemId)
                .orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        if (bem.isStatusBaixa()) {
            throw new IllegalStateException("Bem baixado não pode ter a foto principal removida.");
        }
        String oldKey = bem.getImagem();
        if (oldKey == null || oldKey.isBlank()) {
            throw new PatrimonioService.RecursoNaoEncontrado("Bem '" + bemId + "' não possui foto cadastrada.");
        }
        patrimonioStore.updateBemImagem(bemId, null);
        safeDeleteObject(oldKey);
    }

    // =========================================================================
    // Anexos Documentais do Bem Patrimonial
    // =========================================================================

    @Auditable(operacao = "UPLOAD_ANEXO_BEM", recurso = "patrimonio")
    public BemAnexo adicionarAnexo(String bemId, BemAnexo.TipoAnexo tipoAnexo, String descricao,
                                   byte[] bytes, String nomeOriginal, String uploadedBy) {
        patrimonioStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        if (tipoAnexo == null) {
            throw new IllegalArgumentException("tipoAnexo obrigatório.");
        }

        MidiaValidator.ArquivoValidado validado = MidiaValidator.validarAnexo(bytes);
        String safeName = MidiaValidator.sanitizarNomeArquivo(nomeOriginal, validado.extensao());
        String objectKey = "bens/" + MidiaValidator.sanitizarSegmentoChave(bemId)
                + "/anexos/" + UUID.randomUUID() + "." + validado.extensao();

        storage.putObject(objectKey, bytes, validado.contentType());
        try {
            var anexo = new BemAnexo(
                    bemId, tipoAnexo, descricao, objectKey, safeName,
                    validado.contentType(), validado.tamanhoBytes(), validado.sha256(),
                    uploadedBy != null && !uploadedBy.isBlank() ? uploadedBy : "system",
                    Instant.now());
            return patrimonioStore.saveAnexo(anexo);
        } catch (RuntimeException e) {
            safeDeleteObject(objectKey);
            throw e;
        }
    }

    public List<BemAnexo> listarAnexos(String bemId) {
        patrimonioStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        return patrimonioStore.findAnexosByBem(bemId);
    }

    public AnexoDownload obterAnexoParaDownload(String bemId, Long anexoId) {
        BemAnexo anexo = patrimonioStore.findAnexo(anexoId)
                .filter(a -> a.getBemId().equals(bemId))
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado(
                        "Anexo " + anexoId + " não encontrado para o bem '" + bemId + "'."));
        ArquivoStoragePort.StoredObject obj = storage.getObject(anexo.getObjectKey())
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado(
                        "Conteúdo do anexo " + anexoId + " não encontrado no storage."));
        return new AnexoDownload(anexo, obj);
    }

    @Auditable(operacao = "REMOVER_ANEXO_BEM", recurso = "patrimonio")
    public void removerAnexo(String bemId, Long anexoId, int expectedVersion) {
        BemPatrimonial bem = patrimonioStore.findBem(bemId)
                .orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        BemAnexo anexo = patrimonioStore.findAnexo(anexoId)
                .filter(a -> a.getBemId().equals(bemId))
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado(
                        "Anexo " + anexoId + " não encontrado para o bem '" + bemId + "'."));

        // Imutabilidade probatória
        if (bem.isStatusBaixa()) {
            throw new IllegalStateException(
                    "Imutabilidade probatória: não é permitido excluir anexos de bem já baixado.");
        }
        if (anexo.getTipoAnexo().isProbatorio()) {
            throw new IllegalStateException(
                    "Imutabilidade probatória: documentos oficiais do tipo "
                    + anexo.getTipoAnexo().name() + " não podem ser excluídos.");
        }

        patrimonioStore.deleteAnexo(anexoId, expectedVersion);
        safeDeleteObject(anexo.getObjectKey());
    }

    @Auditable(operacao = "EMITIR_DOSSIE_PDF", recurso = "patrimonio")
    public RelatorioGerado gerarDossiePdf(String bemId, String usuarioId) {
        return dossiePdfService.gerarDossieUnificado(bemId, usuarioId);
    }

    // =========================================================================
    // Avatar de Conta de Usuário
    // =========================================================================

    @Auditable(operacao = "UPLOAD_AVATAR", recurso = "account")
    public UploadAvatarResult atualizarAvatarUsuario(String userId, byte[] bytes, String nomeOriginal) {
        IdentityStore.UserRecord user = identityStore.findUser(userId)
                .orElseThrow(AccountService.AccountNotFound::new);

        MidiaValidator.ArquivoValidado validado = MidiaValidator.validarFoto(bytes);
        String oldKey = user.imagem();
        String newKey = "accounts/" + MidiaValidator.sanitizarSegmentoChave(userId)
                + "/avatar-" + UUID.randomUUID() + "." + validado.extensao();

        storage.putObject(newKey, bytes, validado.contentType());
        try {
            identityStore.updateUserImagem(userId, newKey);
        } catch (RuntimeException e) {
            safeDeleteObject(newKey);
            throw e;
        }

        if (oldKey != null && !oldKey.isBlank() && !oldKey.equals(newKey)) {
            safeDeleteObject(oldKey);
        }

        IdentityStore.UserRecord atualizado = identityStore.findUser(userId)
                .orElseThrow(AccountService.AccountNotFound::new);
        return new UploadAvatarResult(atualizado, newKey, validado.contentType(), validado.tamanhoBytes(), validado.sha256());
    }

    public ArquivoStoragePort.StoredObject obterAvatarUsuario(String userId) {
        IdentityStore.UserRecord user = identityStore.findUser(userId)
                .orElseThrow(AccountService.AccountNotFound::new);
        if (user.imagem() == null || user.imagem().isBlank()) {
            throw new PatrimonioService.RecursoNaoEncontrado("Usuário não possui avatar cadastrado.");
        }
        return storage.getObject(user.imagem())
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado(
                        "Arquivo de avatar não encontrado no storage."));
    }

    private void safeDeleteObject(String key) {
        try {
            storage.deleteObject(key);
        } catch (Exception e) {
            log.warn("Falha ao remover objeto antigo '{}' no storage: {}", key, e.getMessage());
        }
    }

    public record UploadFotoResult(BemPatrimonial bem, String objectKey, String contentType, long tamanhoBytes, String sha256) {}
    public record UploadAvatarResult(IdentityStore.UserRecord user, String objectKey, String contentType, long tamanhoBytes, String sha256) {}
    public record AnexoDownload(BemAnexo anexo, ArquivoStoragePort.StoredObject object) {}
}
