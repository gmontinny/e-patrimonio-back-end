package br.com.gmontinny.domain.integracao;

public class MapeamentoDominioTce {

    private final Long id;
    private final int version;
    private final String tceCodigo;
    private final String layoutVersao;
    private final String enumInterno;   // ex: "Baixa.Modalidade.DOACAO"
    private final String codigoTce;     // ex: "02"
    private final String descricao;

    public MapeamentoDominioTce(String tceCodigo, String layoutVersao,
                                 String enumInterno, String codigoTce, String descricao) {
        this(null, 0, tceCodigo, layoutVersao, enumInterno, codigoTce, descricao);
    }

    public MapeamentoDominioTce(Long id, int version, String tceCodigo, String layoutVersao,
                                 String enumInterno, String codigoTce, String descricao) {
        if (tceCodigo == null || tceCodigo.isBlank()) throw new IllegalArgumentException("tceCodigo obrigatório");
        if (layoutVersao == null || layoutVersao.isBlank()) throw new IllegalArgumentException("layoutVersao obrigatório");
        if (enumInterno == null || enumInterno.isBlank()) throw new IllegalArgumentException("enumInterno obrigatório");
        if (codigoTce == null || codigoTce.isBlank()) throw new IllegalArgumentException("codigoTce obrigatório");
        this.id = id;
        this.version = version;
        this.tceCodigo = tceCodigo.trim();
        this.layoutVersao = layoutVersao.trim();
        this.enumInterno = enumInterno.trim();
        this.codigoTce = codigoTce.trim();
        this.descricao = descricao;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getTceCodigo() { return tceCodigo; }
    public String getLayoutVersao() { return layoutVersao; }
    public String getEnumInterno() { return enumInterno; }
    public String getCodigoTce() { return codigoTce; }
    public String getDescricao() { return descricao; }
}
