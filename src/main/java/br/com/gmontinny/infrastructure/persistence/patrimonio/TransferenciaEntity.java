package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "transferencia_bem")
class TransferenciaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "bem_id", nullable = false, length = 50)
    String bemId;

    @Column(name = "local_origem_id", nullable = false)
    Long localOrigemId;

    @Column(name = "local_destino_id", nullable = false)
    Long localDestinoId;

    @Column(name = "coordenada_origem_lat")
    Double coordenadaOrigemLat;

    @Column(name = "coordenada_origem_lon")
    Double coordenadaOrigemLon;

    @Column(name = "coordenada_destino_lat")
    Double coordenadaDestinoLat;

    @Column(name = "coordenada_destino_lon")
    Double coordenadaDestinoLon;

    @Column(nullable = false)
    LocalDate data;

    @Column(name = "usuario_id", nullable = false, length = 36)
    String usuarioId;

    @Column(length = 255)
    String motivo;

    @Column(nullable = false, length = 20)
    String situacao;

    @Version
    long version;
}
