package br.com.gmontinny.domain.patrimonio;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Evento contábil prospectivo de Reavaliação, Impairment (redução ao valor recuperável)
 * ou Reversão de Impairment conforme NBC TSP 07 / NBC TSP 09.
 * Nunca altera lançamentos passados — ajusta a base contábil para competências futuras.
 */
public class AjusteValorContabil {

    public enum Tipo {
        REAVALIACAO,
        IMPAIRMENT,
        REVERSAO_IMPAIRMENT
    }

    private final Long id;
    private final int version;
    private final String bemId;
    private final Tipo tipo;
    private final LocalDate dataEvento;
    private final BigDecimal valorContabilAnterior;
    private final BigDecimal valorNovo;
    private final BigDecimal diferenca;
    private final Integer novaVidaUtilMeses;
    private final BigDecimal novoValorResidual;
    private final String processoAdministrativo;
    private final String laudoAvaliacao;
    private final String responsavelTecnico;
    private final String usuarioId;
    private final Instant criadoEm;

    public AjusteValorContabil(String bemId, Tipo tipo, LocalDate dataEvento,
                               BigDecimal valorContabilAnterior, BigDecimal valorNovo,
                               Integer novaVidaUtilMeses, BigDecimal novoValorResidual,
                               String processoAdministrativo, String laudoAvaliacao,
                               String responsavelTecnico, String usuarioId, Instant criadoEm) {
        this(null, 0, bemId, tipo, dataEvento, valorContabilAnterior, valorNovo,
                valorNovo != null && valorContabilAnterior != null
                        ? valorNovo.subtract(valorContabilAnterior) : null,
                novaVidaUtilMeses, novoValorResidual, processoAdministrativo,
                laudoAvaliacao, responsavelTecnico, usuarioId, criadoEm);
    }

    public AjusteValorContabil(Long id, int version, String bemId, Tipo tipo, LocalDate dataEvento,
                               BigDecimal valorContabilAnterior, BigDecimal valorNovo, BigDecimal diferenca,
                               Integer novaVidaUtilMeses, BigDecimal novoValorResidual,
                               String processoAdministrativo, String laudoAvaliacao,
                               String responsavelTecnico, String usuarioId, Instant criadoEm) {
        if (bemId == null || bemId.isBlank()) throw new IllegalArgumentException("bemId obrigatório");
        if (tipo == null) throw new IllegalArgumentException("tipo de ajuste obrigatório");
        if (dataEvento == null) throw new IllegalArgumentException("dataEvento obrigatória");
        if (valorContabilAnterior == null || valorContabilAnterior.compareTo(BigDecimal.ZERO) < 0)
            throw new IllegalArgumentException("valorContabilAnterior inválido");
        if (valorNovo == null || valorNovo.compareTo(BigDecimal.ZERO) < 0)
            throw new IllegalArgumentException("valorNovo não pode ser negativo");
        if (tipo == Tipo.IMPAIRMENT && valorNovo.compareTo(valorContabilAnterior) >= 0) {
            throw new IllegalArgumentException(
                    "IMPAIRMENT deve reduzir o valor contábil líquido (valorNovo < valorContabilAnterior)");
        }
        if (tipo == Tipo.REVERSAO_IMPAIRMENT && valorNovo.compareTo(valorContabilAnterior) <= 0) {
            throw new IllegalArgumentException(
                    "REVERSAO_IMPAIRMENT deve elevar o valor contábil líquido (valorNovo > valorContabilAnterior)");
        }
        if (novaVidaUtilMeses != null && novaVidaUtilMeses <= 0)
            throw new IllegalArgumentException("novaVidaUtilMeses deve ser positiva");
        if (novoValorResidual != null && (novoValorResidual.compareTo(BigDecimal.ZERO) < 0
                || novoValorResidual.compareTo(valorNovo) > 0)) {
            throw new IllegalArgumentException("novoValorResidual deve estar entre 0 e valorNovo");
        }
        if (processoAdministrativo == null || processoAdministrativo.isBlank())
            throw new IllegalArgumentException("processoAdministrativo obrigatório");
        if (laudoAvaliacao == null || laudoAvaliacao.isBlank())
            throw new IllegalArgumentException("laudoAvaliacao obrigatório");
        if (responsavelTecnico == null || responsavelTecnico.isBlank())
            throw new IllegalArgumentException("responsavelTecnico obrigatório");
        if (usuarioId == null || usuarioId.isBlank())
            throw new IllegalArgumentException("usuarioId obrigatório");

        this.id = id;
        this.version = version;
        this.bemId = bemId.trim();
        this.tipo = tipo;
        this.dataEvento = dataEvento;
        this.valorContabilAnterior = valorContabilAnterior;
        this.valorNovo = valorNovo;
        this.diferenca = diferenca != null ? diferenca : valorNovo.subtract(valorContabilAnterior);
        this.novaVidaUtilMeses = novaVidaUtilMeses;
        this.novoValorResidual = novoValorResidual;
        this.processoAdministrativo = processoAdministrativo.trim();
        this.laudoAvaliacao = laudoAvaliacao.trim();
        this.responsavelTecnico = responsavelTecnico.trim();
        this.usuarioId = usuarioId.trim();
        this.criadoEm = criadoEm != null ? criadoEm : Instant.now();
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getBemId() { return bemId; }
    public Tipo getTipo() { return tipo; }
    public LocalDate getDataEvento() { return dataEvento; }
    public BigDecimal getValorContabilAnterior() { return valorContabilAnterior; }
    public BigDecimal getValorNovo() { return valorNovo; }
    public BigDecimal getDiferenca() { return diferenca; }
    public Integer getNovaVidaUtilMeses() { return novaVidaUtilMeses; }
    public BigDecimal getNovoValorResidual() { return novoValorResidual; }
    public String getProcessoAdministrativo() { return processoAdministrativo; }
    public String getLaudoAvaliacao() { return laudoAvaliacao; }
    public String getResponsavelTecnico() { return responsavelTecnico; }
    public String getUsuarioId() { return usuarioId; }
    public Instant getCriadoEm() { return criadoEm; }
}
