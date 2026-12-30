package br.com.gmontinny.domain.patrimonio;

import java.time.Instant;
import java.util.Set;

/**
 * Metadados de anexo documental ou foto adicional vinculado a um {@link BemPatrimonial}.
 * O conteúdo binário reside exclusivamente no Object Storage (Silo S3), referenciado por {@code objectKey}.
 */
public class BemAnexo {

    public enum TipoAnexo {
        NOTA_FISCAL,
        LAUDO_BAIXA,
        BOLETIM_OCORRENCIA,
        TERMO_ASSINADO,
        FOTO_ADICIONAL,
        OUTRO;

        private static final Set<TipoAnexo> PROBATORIOS = Set.of(
                LAUDO_BAIXA, BOLETIM_OCORRENCIA, TERMO_ASSINADO);

        public boolean isProbatorio() {
            return PROBATORIOS.contains(this);
        }
    }

    private final Long id;
    private final int version;
    private final String bemId;
    private final TipoAnexo tipoAnexo;
    private final String descricao;
    private final String objectKey;
    private final String nomeOriginal;
    private final String contentType;
    private final long tamanhoBytes;
    private final String sha256;
    private final String uploadedBy;
    private final Instant uploadedAt;

    public BemAnexo(String bemId, TipoAnexo tipoAnexo, String descricao,
                    String objectKey, String nomeOriginal, String contentType,
                    long tamanhoBytes, String sha256, String uploadedBy, Instant uploadedAt) {
        this(null, 0, bemId, tipoAnexo, descricao, objectKey, nomeOriginal,
                contentType, tamanhoBytes, sha256, uploadedBy, uploadedAt);
    }

    public BemAnexo(Long id, int version, String bemId, TipoAnexo tipoAnexo, String descricao,
                    String objectKey, String nomeOriginal, String contentType,
                    long tamanhoBytes, String sha256, String uploadedBy, Instant uploadedAt) {
        if (bemId == null || bemId.isBlank()) throw new IllegalArgumentException("bemId obrigatório");
        if (tipoAnexo == null) throw new IllegalArgumentException("tipoAnexo obrigatório");
        if (objectKey == null || objectKey.isBlank()) throw new IllegalArgumentException("objectKey obrigatório");
        if (nomeOriginal == null || nomeOriginal.isBlank()) throw new IllegalArgumentException("nomeOriginal obrigatório");
        if (contentType == null || contentType.isBlank()) throw new IllegalArgumentException("contentType obrigatório");
        if (tamanhoBytes <= 0) throw new IllegalArgumentException("tamanhoBytes deve ser positivo");
        if (sha256 == null || sha256.length() != 64) throw new IllegalArgumentException("sha256 inválido");
        if (uploadedBy == null || uploadedBy.isBlank()) throw new IllegalArgumentException("uploadedBy obrigatório");
        if (uploadedAt == null) throw new IllegalArgumentException("uploadedAt obrigatório");
        this.id = id;
        this.version = version;
        this.bemId = bemId.trim();
        this.tipoAnexo = tipoAnexo;
        this.descricao = descricao != null ? descricao.trim() : null;
        this.objectKey = objectKey.trim();
        this.nomeOriginal = nomeOriginal.trim();
        this.contentType = contentType.trim();
        this.tamanhoBytes = tamanhoBytes;
        this.sha256 = sha256;
        this.uploadedBy = uploadedBy.trim();
        this.uploadedAt = uploadedAt;
    }

    public boolean isPdf() {
        return "application/pdf".equalsIgnoreCase(contentType);
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getBemId() { return bemId; }
    public TipoAnexo getTipoAnexo() { return tipoAnexo; }
    public String getDescricao() { return descricao; }
    public String getObjectKey() { return objectKey; }
    public String getNomeOriginal() { return nomeOriginal; }
    public String getContentType() { return contentType; }
    public long getTamanhoBytes() { return tamanhoBytes; }
    public String getSha256() { return sha256; }
    public String getUploadedBy() { return uploadedBy; }
    public Instant getUploadedAt() { return uploadedAt; }
}
