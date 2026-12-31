package br.com.gmontinny.domain.catalogo;

import java.util.Locale;

public class Secretaria {

    private final Long id;
    private final int version;
    private String descricao;
    private String sigla;

    public Secretaria(String descricao) { this(null, 0, descricao, null); }

    public Secretaria(String descricao, String sigla) { this(null, 0, descricao, sigla); }

    public Secretaria(Long id, int version, String descricao) { this(id, version, descricao, null); }

    public Secretaria(Long id, int version, String descricao, String sigla) {
        if (id != null && id <= 0) throw new IllegalArgumentException("id inválido");
        if (version < 0) throw new IllegalArgumentException("version inválido");
        this.id = id;
        this.version = version;
        this.descricao = validarDescricao(descricao);
        this.sigla = normalizarSigla(sigla);
    }

    public void alterarDescricao(String descricao) { this.descricao = validarDescricao(descricao); }

    public void alterar(String descricao, String sigla) {
        this.descricao = validarDescricao(descricao);
        this.sigla = normalizarSigla(sigla);
    }

    public String nomeExibicao() {
        return sigla != null ? sigla + " — " + descricao : descricao;
    }

    private static String validarDescricao(String d) {
        String t = d == null ? "" : d.trim();
        if (t.isBlank()) throw new IllegalArgumentException("descrição inválida");
        if (t.length() > 255) throw new IllegalArgumentException("descrição muito longa");
        return t;
    }

    private static String normalizarSigla(String s) {
        if (s == null) return null;
        String t = s.trim().toUpperCase(Locale.ROOT);
        if (t.isBlank()) return null;
        if (t.length() > 20) throw new IllegalArgumentException("sigla muito longa (máximo 20 caracteres)");
        return t;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getDescricao() { return descricao; }
    public String getSigla() { return sigla; }
}
