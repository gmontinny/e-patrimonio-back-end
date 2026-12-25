package br.com.gmontinny.domain.catalogo;

public class Modelo {

    private final Long id;
    private final int version;
    private String descricao;
    private final Long marcaId;

    public Modelo(String descricao, Long marcaId) {
        this(null, 0, descricao, marcaId);
    }

    public Modelo(Long id, int version, String descricao, Long marcaId) {
        if (id != null && id <= 0) throw new IllegalArgumentException("id inválido");
        if (version < 0) throw new IllegalArgumentException("version inválido");
        if (marcaId == null || marcaId <= 0) throw new IllegalArgumentException("marcaId inválido");
        this.id = id;
        this.version = version;
        this.descricao = validar(descricao);
        this.marcaId = marcaId;
    }

    public void alterarDescricao(String descricao) { this.descricao = validar(descricao); }

    private static String validar(String descricao) {
        String trimmed = descricao == null ? "" : descricao.trim();
        if (trimmed.isBlank()) throw new IllegalArgumentException("descrição inválida");
        if (trimmed.length() > 255) throw new IllegalArgumentException("descrição muito longa");
        return trimmed;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getDescricao() { return descricao; }
    public Long getMarcaId() { return marcaId; }
}
