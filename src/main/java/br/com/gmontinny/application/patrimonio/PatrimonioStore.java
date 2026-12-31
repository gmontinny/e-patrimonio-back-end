package br.com.gmontinny.application.patrimonio;

/**
 * Porta composta de compatibilidade do Bounded Context de Patrimônio.
 * Novos serviços e consumidores devem injetar diretamente a porta coesa do seu subdomínio:
 * {@link BemStore}, {@link MovimentacaoStore}, {@link DepreciacaoStore},
 * {@link EnteStore}, {@link TermoStore} ou {@link InventarioStore}.
 */
public interface PatrimonioStore extends
        BemStore,
        MovimentacaoStore,
        DepreciacaoStore,
        EnteStore,
        TermoStore,
        InventarioStore {
}
