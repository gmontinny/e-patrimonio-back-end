package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.Ente;

import java.util.List;

/**
 * Porta de saída para consulta de entes públicos nas APIs oficiais
 * do Tesouro Nacional (SICONFI) e do IBGE (Localidades).
 */
public interface SiconfiIbgeClient {

    /**
     * Consulta entes federativos oficiais filtrando por sigla de UF (ex.: "MT")
     * ou "ALL" para retornar todos os entes brasileiros (estados + municípios + União).
     */
    List<EnteExterno> buscarEntesPorUf(String uf);

    record EnteExterno(
            String nome,
            String uf,
            String codigoIbge,
            Ente.Esfera esfera,
            String cnpj
    ) {}
}
