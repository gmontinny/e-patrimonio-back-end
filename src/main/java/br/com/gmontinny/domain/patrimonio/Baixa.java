package br.com.gmontinny.domain.patrimonio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public class Baixa {

    public enum Modalidade {
        ALIENACAO_LEILAO, DOACAO, PERMUTA, INUTILIZACAO,
        EXTRAVIO_FURTO, SINISTRO, TRANSFERENCIA_EXTERNA
    }

    private final Long id;
    private final int version;
    private final String bemId;
    private final LocalDate data;
    private final LocalTime hora;
    private final Long usuarioId;
    private final Modalidade modalidade;
    private final String processoAdministrativo;
    private final String laudoAta;
    private final BigDecimal valorContabilBaixado;

    /** Construtor legado — mantém compatibilidade */
    public Baixa(String bemId, LocalDate data, LocalTime hora, Long usuarioId) {
        this(null, 0, bemId, data, hora, usuarioId, null, null, null, null);
    }

    /** Construtor de reconstituição legado */
    public Baixa(Long id, int version, String bemId, LocalDate data, LocalTime hora, Long usuarioId) {
        this(id, version, bemId, data, hora, usuarioId, null, null, null, null);
    }

    /** Construtor completo Fase 8 */
    public Baixa(Long id, int version, String bemId, LocalDate data, LocalTime hora,
                 Long usuarioId, Modalidade modalidade, String processoAdministrativo,
                 String laudoAta, BigDecimal valorContabilBaixado) {
        if (bemId == null || bemId.isBlank()) throw new IllegalArgumentException("bem obrigatório");
        if (data == null) throw new IllegalArgumentException("data obrigatória");
        if (hora == null) throw new IllegalArgumentException("hora obrigatória");
        if (usuarioId == null || usuarioId <= 0) throw new IllegalArgumentException("usuário obrigatório");
        this.id = id;
        this.version = version;
        this.bemId = bemId.trim();
        this.data = data;
        this.hora = hora;
        this.usuarioId = usuarioId;
        this.modalidade = modalidade;
        this.processoAdministrativo = processoAdministrativo;
        this.laudoAta = laudoAta;
        this.valorContabilBaixado = valorContabilBaixado;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getBemId() { return bemId; }
    public LocalDate getData() { return data; }
    public LocalTime getHora() { return hora; }
    public Long getUsuarioId() { return usuarioId; }
    public Modalidade getModalidade() { return modalidade; }
    public String getProcessoAdministrativo() { return processoAdministrativo; }
    public String getLaudoAta() { return laudoAta; }
    public BigDecimal getValorContabilBaixado() { return valorContabilBaixado; }
}
