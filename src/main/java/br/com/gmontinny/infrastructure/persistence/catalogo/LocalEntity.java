package br.com.gmontinny.infrastructure.persistence.catalogo;

import jakarta.persistence.*;

@Entity
@Table(name = "catalogo_local")
class LocalEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, length = 255)
    String descricao;

    @Column(name = "setor_id")
    Long setorId;

    @Column(name = "coordenada_lat")
    Double coordenadaLat;

    @Column(name = "coordenada_lon")
    Double coordenadaLon;

    @Version
    long version;
}
