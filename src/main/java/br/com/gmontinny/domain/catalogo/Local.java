package br.com.gmontinny.domain.catalogo;

public class Local {

    private final Long id;
    private final int version;
    private String descricao;
    private final Long setorId;
    private CoordenadaGeografica coordenada;

    public Local(String descricao, Long setorId) { this(null, 0, descricao, setorId, null); }

    public Local(Long id, int version, String descricao, Long setorId) { this(id, version, descricao, setorId, null); }

    public Local(Long id, int version, String descricao, Long setorId, CoordenadaGeografica coordenada) {
        if (id != null && id <= 0) throw new IllegalArgumentException("id inválido");
        if (version < 0) throw new IllegalArgumentException("version inválido");
        if (setorId != null && setorId <= 0) throw new IllegalArgumentException("setorId inválido");
        this.id = id;
        this.version = version;
        this.descricao = validar(descricao);
        this.setorId = setorId;
        this.coordenada = coordenada;
    }

    public void alterarDescricao(String descricao) { this.descricao = validar(descricao); }

    public void definirCoordenada(CoordenadaGeografica coordenada) { this.coordenada = coordenada; }

    private static String validar(String d) {
        String t = d == null ? "" : d.trim();
        if (t.isBlank()) throw new IllegalArgumentException("descrição inválida");
        if (t.length() > 255) throw new IllegalArgumentException("descrição muito longa");
        return t;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getDescricao() { return descricao; }
    public Long getSetorId() { return setorId; }
    public CoordenadaGeografica getCoordenada() { return coordenada; }
}
