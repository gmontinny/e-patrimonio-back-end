package br.com.gmontinny.infrastructure.persistence.catalogo;

import jakarta.persistence.*;

@Entity
@Table(name = "catalogo_fornecedor")
class FornecedorEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "razao_social", nullable = false, length = 150)
    String razaoSocial;

    @Column(name = "nome_fantasia", nullable = false, length = 150)
    String nomeFantasia;

    @Column(nullable = false, length = 14, unique = true)
    String cnpj;

    @Column(nullable = false, length = 150)
    String email;

    @Column(length = 20)
    String telefone;

    @Column(length = 20)
    String celular;

    @Column(length = 100)
    String contato;

    @Column(nullable = false, length = 255)
    String endereco;

    @Column(nullable = false, length = 100)
    String bairro;

    @Version
    long version;
}
