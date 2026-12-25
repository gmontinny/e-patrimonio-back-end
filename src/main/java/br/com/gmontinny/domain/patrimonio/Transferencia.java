package br.com.gmontinny.domain.patrimonio;

import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;

import java.time.LocalDate;

public class Transferencia {

    public enum Situacao { EM_TRANSITO, RECEBIDA, RECUSADA }

    private final Long id;
    private final int version;
    private final String bemId;
    private final Long localOrigemId;
    private final Long localDestinoId;
    private final CoordenadaGeografica coordenadaOrigem;
    private final CoordenadaGeografica coordenadaDestino;
    private final LocalDate data;
    private final Long usuarioId;
    private final String motivo;
    private Situacao situacao;

    /** Construtor legado — mantém compatibilidade */
    public Transferencia(String bemId, Long localOrigemId, Long localDestinoId,
                         CoordenadaGeografica coordenadaOrigem, CoordenadaGeografica coordenadaDestino,
                         LocalDate data, Long usuarioId) {
        this(null, 0, bemId, localOrigemId, localDestinoId,
                coordenadaOrigem, coordenadaDestino, data, usuarioId, null, Situacao.RECEBIDA);
    }

    /** Construtor de reconstituição legado */
    public Transferencia(Long id, int version, String bemId, Long localOrigemId, Long localDestinoId,
                         CoordenadaGeografica coordenadaOrigem, CoordenadaGeografica coordenadaDestino,
                         LocalDate data, Long usuarioId) {
        this(id, version, bemId, localOrigemId, localDestinoId,
                coordenadaOrigem, coordenadaDestino, data, usuarioId, null, Situacao.RECEBIDA);
    }

    /** Construtor completo Fase 8 */
    public Transferencia(Long id, int version, String bemId, Long localOrigemId, Long localDestinoId,
                         CoordenadaGeografica coordenadaOrigem, CoordenadaGeografica coordenadaDestino,
                         LocalDate data, Long usuarioId, String motivo, Situacao situacao) {
        if (bemId == null || bemId.isBlank()) throw new IllegalArgumentException("bem obrigatório");
        if (localOrigemId == null || localOrigemId <= 0) throw new IllegalArgumentException("local de origem obrigatório");
        if (localDestinoId == null || localDestinoId <= 0) throw new IllegalArgumentException("local de destino obrigatório");
        if (localOrigemId.equals(localDestinoId)) throw new IllegalArgumentException("origem e destino não podem ser iguais");
        if (data == null) throw new IllegalArgumentException("data obrigatória");
        if (usuarioId == null || usuarioId <= 0) throw new IllegalArgumentException("usuário obrigatório");
        this.id = id;
        this.version = version;
        this.bemId = bemId.trim();
        this.localOrigemId = localOrigemId;
        this.localDestinoId = localDestinoId;
        this.coordenadaOrigem = coordenadaOrigem;
        this.coordenadaDestino = coordenadaDestino;
        this.data = data;
        this.usuarioId = usuarioId;
        this.motivo = motivo;
        this.situacao = situacao != null ? situacao : Situacao.EM_TRANSITO;
    }

    public void receber() {
        if (situacao != Situacao.EM_TRANSITO)
            throw new IllegalStateException("transferência não está em trânsito");
        this.situacao = Situacao.RECEBIDA;
    }

    public void recusar() {
        if (situacao != Situacao.EM_TRANSITO)
            throw new IllegalStateException("transferência não está em trânsito");
        this.situacao = Situacao.RECUSADA;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getBemId() { return bemId; }
    public Long getLocalOrigemId() { return localOrigemId; }
    public Long getLocalDestinoId() { return localDestinoId; }
    public CoordenadaGeografica getCoordenadaOrigem() { return coordenadaOrigem; }
    public CoordenadaGeografica getCoordenadaDestino() { return coordenadaDestino; }
    public LocalDate getData() { return data; }
    public Long getUsuarioId() { return usuarioId; }
    public String getMotivo() { return motivo; }
    public Situacao getSituacao() { return situacao; }
}
