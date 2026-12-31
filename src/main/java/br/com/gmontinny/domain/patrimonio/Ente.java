package br.com.gmontinny.domain.patrimonio;

import java.util.Locale;

public class Ente {

    public enum Esfera { FEDERAL, ESTADUAL, MUNICIPAL }

    private final Long id;
    private final int version;
    private String nome;
    private String uf;
    private String codigoIbge;
    private Esfera esfera;
    private String cnpj;

    public Ente(String nome, String uf, String codigoIbge, Esfera esfera, String cnpj) {
        this(null, 0, nome, uf, codigoIbge, esfera, cnpj);
    }

    public Ente(Long id, int version, String nome, String uf, String codigoIbge,
                Esfera esfera, String cnpj) {
        this.id = id;
        this.version = version;
        atualizar(nome, uf, codigoIbge, esfera, cnpj);
    }

    public void atualizar(String nome, String uf, String codigoIbge, Esfera esfera, String cnpj) {
        if (nome == null || nome.isBlank()) throw new IllegalArgumentException("nome do ente obrigatório");
        String ufNorm = uf == null ? "" : uf.trim().toUpperCase(Locale.ROOT);
        if (ufNorm.length() != 2) throw new IllegalArgumentException("UF deve ter 2 caracteres");
        if (codigoIbge == null || codigoIbge.isBlank()) throw new IllegalArgumentException("código IBGE obrigatório");
        if (esfera == null) throw new IllegalArgumentException("esfera obrigatória");
        if (cnpj == null || cnpj.isBlank()) throw new IllegalArgumentException("CNPJ obrigatório");
        this.nome = nome.trim();
        this.uf = ufNorm;
        this.codigoIbge = codigoIbge.trim();
        this.esfera = esfera;
        this.cnpj = cnpj.trim();
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getNome() { return nome; }
    public String getUf() { return uf; }
    public String getCodigoIbge() { return codigoIbge; }
    public Esfera getEsfera() { return esfera; }
    public String getCnpj() { return cnpj; }
}
