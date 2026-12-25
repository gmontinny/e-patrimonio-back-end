package br.com.gmontinny.application.integracao;

import br.com.gmontinny.domain.integracao.CriticaValidacao;
import br.com.gmontinny.domain.integracao.RemessaTce;

import java.util.List;

public interface ExportadorTcePort {

    /** Identificador único do adaptador, ex: "MT_APLIC", "NACIONAL_MCASP" */
    String tceCodigo();

    /** Versão do layout suportado, ex: "2025" */
    String layoutVersao();

    /** Pré-valida os dados do ente/UG para a competência informada sem persistir nada */
    List<CriticaValidacao> preValidar(Long enteId, Long unidadeGestoraId,
                                      String competencia, RemessaTce.TipoCarga tipoCarga);

    /**
     * Gera o pacote (bytes do arquivo ZIP/JSON/CSV) e retorna o hash SHA-256.
     * O conteúdo gerado deve ser armazenado externamente pelo chamador.
     */
    ExportResult exportar(Long enteId, Long unidadeGestoraId,
                          String competencia, RemessaTce.TipoCarga tipoCarga);

    record ExportResult(byte[] conteudo, String hashSha256, String nomeArquivo) {}
}
