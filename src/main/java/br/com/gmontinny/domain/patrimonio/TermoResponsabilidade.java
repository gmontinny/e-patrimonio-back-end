package br.com.gmontinny.domain.patrimonio;

import java.time.LocalDate;

public class TermoResponsabilidade {

    public enum Situacao { VIGENTE, ENCERRADO }

    private final Long id;
    private final int version;
    private final String bemId;
    private final String guardiaoUserId;
    private final LocalDate dataEmissao;
    private Situacao situacao;
    private LocalDate dataEncerramento;

    public TermoResponsabilidade(String bemId, String guardiaoUserId, LocalDate dataEmissao) {
        this(null, 0, bemId, guardiaoUserId, dataEmissao, Situacao.VIGENTE, null);
    }

    public TermoResponsabilidade(Long id, int version, String bemId, String guardiaoUserId,
                                  LocalDate dataEmissao, Situacao situacao,
                                  LocalDate dataEncerramento) {
        if (bemId == null || bemId.isBlank()) throw new IllegalArgumentException("bem obrigatório");
        if (guardiaoUserId == null || guardiaoUserId.isBlank()) throw new IllegalArgumentException("guardião obrigatório");
        if (dataEmissao == null) throw new IllegalArgumentException("data de emissão obrigatória");
        if (situacao == null) throw new IllegalArgumentException("situação obrigatória");
        this.id = id;
        this.version = version;
        this.bemId = bemId.trim();
        this.guardiaoUserId = guardiaoUserId.trim();
        this.dataEmissao = dataEmissao;
        this.situacao = situacao;
        this.dataEncerramento = dataEncerramento;
    }

    public void encerrar(LocalDate dataEncerramento) {
        if (this.situacao == Situacao.ENCERRADO)
            throw new IllegalStateException("termo já encerrado");
        if (dataEncerramento == null || dataEncerramento.isBefore(this.dataEmissao))
            throw new IllegalArgumentException("data de encerramento inválida");
        this.situacao = Situacao.ENCERRADO;
        this.dataEncerramento = dataEncerramento;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getBemId() { return bemId; }
    public String getGuardiaoUserId() { return guardiaoUserId; }
    public LocalDate getDataEmissao() { return dataEmissao; }
    public Situacao getSituacao() { return situacao; }
    public LocalDate getDataEncerramento() { return dataEncerramento; }
}
