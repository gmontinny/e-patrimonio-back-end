package br.com.gmontinny.domain.patrimonio;

import java.time.LocalDate;
import java.time.LocalTime;

public class Baixa {

    private final Long id;
    private final int version;
    private final String bemId;
    private final LocalDate data;
    private final LocalTime hora;
    private final Long usuarioId;

    public Baixa(String bemId, LocalDate data, LocalTime hora, Long usuarioId) {
        this(null, 0, bemId, data, hora, usuarioId);
    }

    public Baixa(Long id, int version, String bemId, LocalDate data, LocalTime hora, Long usuarioId) {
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
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getBemId() { return bemId; }
    public LocalDate getData() { return data; }
    public LocalTime getHora() { return hora; }
    public Long getUsuarioId() { return usuarioId; }
}
