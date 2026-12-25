package br.com.gmontinny.domain.integracao;

import java.time.LocalDateTime;

public class RemessaTce {

    public enum TipoCarga {
        CARGA_INICIAL, MENSAL, INVENTARIO_ANUAL, RETIFICADORA
    }

    public enum Status {
        PRE_VALIDADA, GERADA_VALIDADA, ENVIADA, ACEITA, REJEITADA
    }

    private final Long id;
    private final int version;
    private final Long enteId;
    private final Long unidadeGestoraId;
    private final String tceCodigo;       // ex: "MT_APLIC", "NACIONAL_MCASP"
    private final String layoutVersao;    // ex: "2025"
    private final String competencia;     // ex: "2025-01"
    private final TipoCarga tipoCarga;
    private Status status;
    private final LocalDateTime geradoEm;
    private String hashSha256;
    private String protocolo;
    private Long remessaOrigemId;         // preenchido em RETIFICADORA
    private byte[] conteudoArquivo;
    private String nomeArquivo;
    private String contentType;

    /** Construtor de criação — status inicial PRE_VALIDADA */
    public RemessaTce(Long enteId, Long unidadeGestoraId, String tceCodigo,
                      String layoutVersao, String competencia, TipoCarga tipoCarga) {
        this(null, 0, enteId, unidadeGestoraId, tceCodigo, layoutVersao,
             competencia, tipoCarga, Status.PRE_VALIDADA, LocalDateTime.now(), null, null, null);
    }

    /** Construtor de reconstituição */
    public RemessaTce(Long id, int version, Long enteId, Long unidadeGestoraId,
                      String tceCodigo, String layoutVersao, String competencia,
                      TipoCarga tipoCarga, Status status, LocalDateTime geradoEm,
                      String hashSha256, String protocolo, Long remessaOrigemId) {
        if (enteId == null) throw new IllegalArgumentException("enteId obrigatório");
        if (tceCodigo == null || tceCodigo.isBlank()) throw new IllegalArgumentException("tceCodigo obrigatório");
        if (layoutVersao == null || layoutVersao.isBlank()) throw new IllegalArgumentException("layoutVersao obrigatório");
        if (competencia == null || competencia.isBlank()) throw new IllegalArgumentException("competencia obrigatória");
        if (tipoCarga == null) throw new IllegalArgumentException("tipoCarga obrigatória");
        if (status == null) throw new IllegalArgumentException("status obrigatório");
        this.id = id;
        this.version = version;
        this.enteId = enteId;
        this.unidadeGestoraId = unidadeGestoraId;
        this.tceCodigo = tceCodigo.trim();
        this.layoutVersao = layoutVersao.trim();
        this.competencia = competencia.trim();
        this.tipoCarga = tipoCarga;
        this.status = status;
        this.geradoEm = geradoEm;
        this.hashSha256 = hashSha256;
        this.protocolo = protocolo;
        this.remessaOrigemId = remessaOrigemId;
    }

    public void marcarGerada(String hashSha256, byte[] conteudoArquivo,
                              String nomeArquivo, String contentType) {
        if (this.status != Status.PRE_VALIDADA)
            throw new IllegalStateException("remessa deve estar PRE_VALIDADA para ser gerada");
        if (hashSha256 == null || hashSha256.isBlank())
            throw new IllegalArgumentException("hash obrigatório");
        this.hashSha256 = hashSha256.trim();
        this.conteudoArquivo = conteudoArquivo;
        this.nomeArquivo = nomeArquivo;
        this.contentType = contentType;
        this.status = Status.GERADA_VALIDADA;
    }

    /** Sobrecarga legado — mantém compatibilidade com testes existentes */
    public void marcarGerada(String hashSha256) {
        marcarGerada(hashSha256, null, null, null);
    }

    /** Reconstituição de arquivo — usado apenas pela camada de persistência */
    public void marcarArquivo(byte[] conteudo, String nome, String tipo) {
        this.conteudoArquivo = conteudo;
        this.nomeArquivo = nome;
        this.contentType = tipo;
    }

    public void marcarEnviada() {
        if (this.status != Status.GERADA_VALIDADA)
            throw new IllegalStateException("remessa deve estar GERADA_VALIDADA para ser enviada");
        this.status = Status.ENVIADA;
    }

    public void registrarProtocolo(String protocolo) {
        if (this.status != Status.ENVIADA)
            throw new IllegalStateException("remessa deve estar ENVIADA para registrar protocolo");
        if (protocolo == null || protocolo.isBlank())
            throw new IllegalArgumentException("protocolo obrigatório");
        this.protocolo = protocolo.trim();
        this.status = Status.ACEITA;
    }

    public void rejeitar() {
        if (this.status != Status.ENVIADA)
            throw new IllegalStateException("remessa deve estar ENVIADA para ser rejeitada");
        this.status = Status.REJEITADA;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public Long getEnteId() { return enteId; }
    public Long getUnidadeGestoraId() { return unidadeGestoraId; }
    public String getTceCodigo() { return tceCodigo; }
    public String getLayoutVersao() { return layoutVersao; }
    public String getCompetencia() { return competencia; }
    public TipoCarga getTipoCarga() { return tipoCarga; }
    public Status getStatus() { return status; }
    public LocalDateTime getGeradoEm() { return geradoEm; }
    public String getHashSha256() { return hashSha256; }
    public String getProtocolo() { return protocolo; }
    public Long getRemessaOrigemId() { return remessaOrigemId; }
    public byte[] getConteudoArquivo() { return conteudoArquivo; }
    public String getNomeArquivo() { return nomeArquivo; }
    public String getContentType() { return contentType; }
}
