package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "ajuste_valor_contabil")
public class AjusteValorContabilEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "bem_id", nullable = false, length = 50)
    private String bemId;

    @Column(nullable = false, length = 30)
    private String tipo;

    @Column(name = "data_evento", nullable = false)
    private LocalDate dataEvento;

    @Column(name = "valor_contabil_anterior", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorContabilAnterior;

    @Column(name = "valor_novo", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorNovo;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal diferenca;

    @Column(name = "nova_vida_util_meses")
    private Integer novaVidaUtilMeses;

    @Column(name = "novo_valor_residual", precision = 15, scale = 2)
    private BigDecimal novoValorResidual;

    @Column(name = "processo_administrativo", nullable = false, length = 100)
    private String processoAdministrativo;

    @Column(name = "laudo_avaliacao", nullable = false, length = 255)
    private String laudoAvaliacao;

    @Column(name = "responsavel_tecnico", nullable = false, length = 150)
    private String responsavelTecnico;

    @Column(name = "usuario_id", nullable = false, length = 36)
    private String usuarioId;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public long getVersion() { return version; }
    public void setVersion(long version) { this.version = version; }
    public String getBemId() { return bemId; }
    public void setBemId(String bemId) { this.bemId = bemId; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public LocalDate getDataEvento() { return dataEvento; }
    public void setDataEvento(LocalDate dataEvento) { this.dataEvento = dataEvento; }
    public BigDecimal getValorContabilAnterior() { return valorContabilAnterior; }
    public void setValorContabilAnterior(BigDecimal valorContabilAnterior) { this.valorContabilAnterior = valorContabilAnterior; }
    public BigDecimal getValorNovo() { return valorNovo; }
    public void setValorNovo(BigDecimal valorNovo) { this.valorNovo = valorNovo; }
    public BigDecimal getDiferenca() { return diferenca; }
    public void setDiferenca(BigDecimal diferenca) { this.diferenca = diferenca; }
    public Integer getNovaVidaUtilMeses() { return novaVidaUtilMeses; }
    public void setNovaVidaUtilMeses(Integer novaVidaUtilMeses) { this.novaVidaUtilMeses = novaVidaUtilMeses; }
    public BigDecimal getNovoValorResidual() { return novoValorResidual; }
    public void setNovoValorResidual(BigDecimal novoValorResidual) { this.novoValorResidual = novoValorResidual; }
    public String getProcessoAdministrativo() { return processoAdministrativo; }
    public void setProcessoAdministrativo(String processoAdministrativo) { this.processoAdministrativo = processoAdministrativo; }
    public String getLaudoAvaliacao() { return laudoAvaliacao; }
    public void setLaudoAvaliacao(String laudoAvaliacao) { this.laudoAvaliacao = laudoAvaliacao; }
    public String getResponsavelTecnico() { return responsavelTecnico; }
    public void setResponsavelTecnico(String responsavelTecnico) { this.responsavelTecnico = responsavelTecnico; }
    public String getUsuarioId() { return usuarioId; }
    public void setUsuarioId(String usuarioId) { this.usuarioId = usuarioId; }
    public Instant getCriadoEm() { return criadoEm; }
    public void setCriadoEm(Instant criadoEm) { this.criadoEm = criadoEm; }
}
