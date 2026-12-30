package br.com.gmontinny.it;

import br.com.gmontinny.application.integracao.IntegracaoTceService;
import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.integracao.CriticaValidacao;
import br.com.gmontinny.domain.integracao.RemessaTce;
import br.com.gmontinny.domain.patrimonio.Ente;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@Transactional
class IntegracaoTceIT extends AbstractIntegrationTest {

    @Autowired
    IntegracaoTceService integracaoService;

    @Autowired
    PatrimonioService patrimonioService;

    @Test
    void listarLayoutsRetornaAdaptadoresCadastrados() {
        var layouts = integracaoService.listarLayouts();
        assertFalse(layouts.isEmpty(), "deve haver ao menos um adaptador registrado");
        assertTrue(layouts.stream().anyMatch(l -> "NACIONAL_MCASP".equals(l.tceCodigo())),
                "adaptador NACIONAL_MCASP deve estar registrado");
        assertTrue(layouts.stream().anyMatch(l -> "MT_APLIC".equals(l.tceCodigo())),
                "adaptador MT_APLIC deve estar registrado");
    }

    @Test
    void preValidarNacionalMcaspSemUgRetornaErro() {
        var criticas = integracaoService.preValidar(
                1L, null, "NACIONAL_MCASP", "2025", "2025-01",
                RemessaTce.TipoCarga.MENSAL);

        assertTrue(criticas.stream()
                .anyMatch(c -> c.getSeveridade() == CriticaValidacao.Severidade.ERRO),
                "deve retornar ERRO quando unidadeGestoraId é nulo");
    }

    @Test
    void preValidarNacionalMcaspUgSemBensRetornaAviso() {
        var ente = patrimonioService.criarEnte("Município IT", "MT", "5100250",
                Ente.Esfera.MUNICIPAL, "11.111.111/0001-11");
        var ug = patrimonioService.criarUnidadeGestora(ente.getId(), "UG-IT-001", "UG Teste IT");

        var criticas = integracaoService.preValidar(
                ente.getId(), ug.getId(), "NACIONAL_MCASP", "2025", "2025-01",
                RemessaTce.TipoCarga.MENSAL);

        assertTrue(criticas.stream()
                .anyMatch(c -> c.getSeveridade() == CriticaValidacao.Severidade.AVISO),
                "deve retornar AVISO quando não há bens na UG");
        assertTrue(criticas.stream()
                .noneMatch(c -> c.getSeveridade() == CriticaValidacao.Severidade.ERRO),
                "não deve retornar ERRO quando não há bens (apenas AVISO)");
    }

    @Test
    void gerarRemessaNacionalMcaspComUgSemBens() {
        var ente = patrimonioService.criarEnte("Município IT3", "MT", "5100400",
                Ente.Esfera.MUNICIPAL, "33.333.333/0001-33");
        var ug = patrimonioService.criarUnidadeGestora(ente.getId(), "UG-IT-003", "UG Teste IT3");

        // NACIONAL_MCASP com UG sem bens retorna apenas AVISO — gerarRemessa não deve lançar RemessaComCriticas
        var remessa = integracaoService.gerarRemessa(
                ente.getId(), ug.getId(), "NACIONAL_MCASP", "2025", "2025-01",
                RemessaTce.TipoCarga.MENSAL);

        assertNotNull(remessa.getId());
        assertEquals(RemessaTce.Status.GERADA_VALIDADA, remessa.getStatus());
        assertNotNull(remessa.getHashSha256());
        assertFalse(remessa.getHashSha256().isBlank());
    }

    @Test
    void cicloCompletoRemessaProtocolo() {
        var ente = patrimonioService.criarEnte("Município IT4", "MT", "5100500",
                Ente.Esfera.MUNICIPAL, "44.444.444/0001-44");
        var ug = patrimonioService.criarUnidadeGestora(ente.getId(), "UG-IT-004", "UG Teste IT4");

        var remessa = integracaoService.gerarRemessa(
                ente.getId(), ug.getId(), "NACIONAL_MCASP", "2025", "2025-02",
                RemessaTce.TipoCarga.MENSAL);

        assertEquals(RemessaTce.Status.GERADA_VALIDADA, remessa.getStatus());

        var comProtocolo = integracaoService.registrarProtocolo(
                remessa.getId(), "PROT-IT-2025-001", remessa.getVersion());

        assertEquals(RemessaTce.Status.ACEITA, comProtocolo.getStatus());
        assertEquals("PROT-IT-2025-001", comProtocolo.getProtocolo());
    }

    @Test
    void findRemessaNaoEncontradaLancaExcecao() {
        assertThrows(IntegracaoTceService.RemessaNaoEncontrada.class, () ->
                integracaoService.findRemessa(999999L));
    }

    @Test
    void adaptadorInexistenteNaoResolve() {
        assertThrows(IllegalArgumentException.class, () ->
                integracaoService.preValidar(1L, 1L, "TCE_INEXISTENTE", "2025",
                        "2025-01", RemessaTce.TipoCarga.MENSAL));
    }

    @Test
    void crudMapeamentoDeParaEListagemRemessas() {
        var criado = integracaoService.criarMapeamento(
                "MT_APLIC", "2025", "Baixa.Modalidade.DOACAO_IT", "02", "Doação IT");
        assertNotNull(criado.getId());
        assertEquals("02", criado.getCodigoTce());

        var lista = integracaoService.listarMapeamentos("MT_APLIC", "2025");
        assertTrue(lista.stream().anyMatch(m -> "Baixa.Modalidade.DOACAO_IT".equals(m.getEnumInterno())));

        var atualizado = integracaoService.atualizarMapeamento(
                criado.getId(), "22", "Doação Atualizada", criado.getVersion());
        assertEquals("22", atualizado.getCodigoTce());
    }
}
