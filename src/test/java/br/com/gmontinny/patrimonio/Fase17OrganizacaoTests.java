package br.com.gmontinny.patrimonio;

import br.com.gmontinny.application.patrimonio.EnteImportacaoService;
import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.application.patrimonio.SiconfiIbgeClient;
import br.com.gmontinny.domain.catalogo.Secretaria;
import br.com.gmontinny.domain.patrimonio.Ente;
import br.com.gmontinny.domain.patrimonio.UnidadeGestora;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class Fase17OrganizacaoTests {

    @Test
    @DisplayName("Secretaria normaliza sigla em maiúsculas, converte branco para null e formata nomeExibicao")
    void secretariaSiglaNormalizacao() {
        var s1 = new Secretaria("Secretaria de Estado de Planejamento e Gestão", "  seplag ");
        assertEquals("SEPLAG", s1.getSigla());
        assertEquals("SEPLAG — Secretaria de Estado de Planejamento e Gestão", s1.nomeExibicao());

        var s2 = new Secretaria("Secretaria Sem Sigla", "   ");
        assertNull(s2.getSigla());
        assertEquals("Secretaria Sem Sigla", s2.nomeExibicao());

        s2.alterar("Secretaria de Fazenda", "sefaz");
        assertEquals("SEFAZ", s2.getSigla());
        assertEquals("SEFAZ — Secretaria de Fazenda", s2.nomeExibicao());

        assertThrows(IllegalArgumentException.class,
                () -> new Secretaria("Secretaria Teste", "SIGLA_MUITO_LONGA_COM_MAIS_DE_20_CHARS"));
    }

    @Test
    @DisplayName("Ente e UnidadeGestora atualizam campos no domínio e respeitam @Version no serviço")
    void atualizarEnteEUnidadeGestora() {
        var store = mock(PatrimonioStore.class);
        var service = new PatrimonioService(store);

        var enteAtual = new Ente(1L, 0, "Prefeitura de Cuiabá", "MT", "5103403",
                Ente.Esfera.MUNICIPAL, "03.533.064/0001-46");
        when(store.findEnte(1L)).thenReturn(Optional.of(enteAtual));
        when(store.updateEnte(any(Ente.class), eq(0))).thenAnswer(inv -> {
            Ente e = inv.getArgument(0);
            return new Ente(e.getId(), 1, e.getNome(), e.getUf(), e.getCodigoIbge(), e.getEsfera(), e.getCnpj());
        });
        when(store.updateEnte(any(Ente.class), eq(99))).thenThrow(new OptimisticLockException());

        var atualizado = service.alterarEnte(1L, "Prefeitura Municipal de Cuiabá", "mt",
                "5103403", Ente.Esfera.MUNICIPAL, "03.533.064/0001-46", 0);
        assertEquals("Prefeitura Municipal de Cuiabá", atualizado.getNome());
        assertEquals("MT", atualizado.getUf());
        assertEquals(1, atualizado.getVersion());

        // Conflito de versão (@Version) propaga OptimisticLockException (-> HTTP 409)
        assertThrows(OptimisticLockException.class, () -> service.alterarEnte(
                1L, "Prefeitura Municipal de Cuiabá", "MT", "5103403",
                Ente.Esfera.MUNICIPAL, "03.533.064/0001-46", 99));

        // Atualização de Unidade Gestora vinculada ao ente
        var ugAtual = new UnidadeGestora(10L, 0, 1L, "UG-01", "SEPLAG");
        when(store.findUnidadeGestora(10L)).thenReturn(Optional.of(ugAtual));
        when(store.updateUnidadeGestora(any(UnidadeGestora.class), eq(0))).thenAnswer(inv -> {
            UnidadeGestora u = inv.getArgument(0);
            return new UnidadeGestora(u.getId(), 1, u.getEnteId(), u.getCodigo(), u.getNome());
        });

        var ugAtualizada = service.alterarUnidadeGestora(1L, 10L, "UG-0101", "SEPLAG-MT", 0);
        assertEquals("UG-0101", ugAtualizada.getCodigo());
        assertEquals("SEPLAG-MT", ugAtualizada.getNome());
        assertEquals(1, ugAtualizada.getVersion());

        // UG de outro ente retorna RecursoNaoEncontrado
        var ugOutroEnte = new UnidadeGestora(11L, 0, 2L, "UG-02", "Outra UG");
        when(store.findUnidadeGestora(11L)).thenReturn(Optional.of(ugOutroEnte));
        assertThrows(PatrimonioService.RecursoNaoEncontrado.class,
                () -> service.alterarUnidadeGestora(1L, 11L, "UG-02", "Outro", 0));
    }

    @Test
    @DisplayName("EnteImportacaoService importa entes de MT e ALL de forma idempotente sem duplicar IBGE/CNPJ")
    void importacaoIdempotenteSiconfiIbge() {
        var store = mock(PatrimonioStore.class);
        var client = mock(SiconfiIbgeClient.class);
        var service = new EnteImportacaoService(store, client);

        var mtEstado = new SiconfiIbgeClient.EnteExterno(
                "Governo do Estado de Mato Grosso", "MT", "51", Ente.Esfera.ESTADUAL, "03.507.415/0001-44");
        var cuiaba = new SiconfiIbgeClient.EnteExterno(
                "Prefeitura Municipal de Cuiabá", "MT", "5103403", Ente.Esfera.MUNICIPAL, "03.533.064/0001-46");
        var varzeaGrande = new SiconfiIbgeClient.EnteExterno(
                "Prefeitura Municipal de Várzea Grande", "MT", "5108402", Ente.Esfera.MUNICIPAL, "03.507.548/0001-10");

        when(client.buscarEntesPorUf("MT")).thenReturn(List.of(mtEstado, cuiaba, varzeaGrande));
        when(store.findEnteByCodigoIbge("51")).thenReturn(Optional.empty());
        when(store.findEnteByCodigoIbge("5103403")).thenReturn(Optional.of(
                new Ente(1L, 0, "Prefeitura Municipal de Cuiabá", "MT", "5103403",
                        Ente.Esfera.MUNICIPAL, "03.533.064/0001-46")));
        when(store.findEnteByCodigoIbge("5108402")).thenReturn(Optional.empty());
        when(store.existsEnteByCnpj("03.507.415/0001-44")).thenReturn(false);
        when(store.existsEnteByCnpj("03.507.548/0001-10")).thenReturn(false);

        var resumo = service.importarPorUf("mt");
        assertEquals("MT", resumo.uf());
        assertEquals(2, resumo.importados());
        assertEquals(1, resumo.ignoradosJaExistentes());
        assertEquals(3, resumo.totalConsultados());
        verify(store, times(2)).saveEnte(any(Ente.class));

        // Valida UF=ALL
        when(client.buscarEntesPorUf("ALL")).thenReturn(List.of());
        var resumoAll = service.importarPorUf("all");
        assertEquals("ALL", resumoAll.uf());
        assertEquals(0, resumoAll.totalConsultados());

        // Rejeita UF inválida
        assertThrows(IllegalArgumentException.class, () -> service.importarPorUf("MATO"));
    }
}
