package br.com.gmontinny.infrastructure.persistence.integracao;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "remessa_tce")
class RemessaTceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Version
    long version;

    @Column(name = "ente_id", nullable = false)
    Long enteId;

    @Column(name = "unidade_gestora_id")
    Long unidadeGestoraId;

    @Column(name = "tce_codigo", nullable = false, length = 30)
    String tceCodigo;

    @Column(name = "layout_versao", nullable = false, length = 10)
    String layoutVersao;

    @Column(nullable = false, length = 7)
    String competencia;

    @Column(name = "tipo_carga", nullable = false, length = 20)
    String tipoCarga;

    @Column(nullable = false, length = 20)
    String status;

    @Column(name = "gerado_em", nullable = false)
    LocalDateTime geradoEm;

    @Column(name = "hash_sha256", length = 64)
    String hashSha256;

    @Column(length = 100)
    String protocolo;

    @Column(name = "remessa_origem_id")
    Long remessaOrigemId;

    @Column(name = "conteudo_arquivo")
    byte[] conteudoArquivo;

    @Column(name = "nome_arquivo", length = 255)
    String nomeArquivo;

    @Column(name = "content_type", length = 50)
    String contentType;
}
