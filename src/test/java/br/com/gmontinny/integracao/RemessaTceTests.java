package br.com.gmontinny.integracao;

import br.com.gmontinny.domain.integracao.CriticaValidacao;
import br.com.gmontinny.domain.integracao.MapeamentoDominioTce;
import br.com.gmontinny.domain.integracao.RemessaTce;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RemessaTceTests {

    private RemessaTce remessaValida() {
        return new RemessaTce(1L, null, "MT_APLIC", "2025", "2025-01",
                RemessaTce.TipoCarga.MENSAL);
    }

    // --- RemessaTce ---

    @Test
    void criacaoComStatusPreValidada() {
        var r = remessaValida();
        assertEquals(RemessaTce.Status.PRE_VALIDADA, r.getStatus());
        assertEquals("MT_APLIC", r.getTceCodigo());
        assertEquals("2025-01", r.getCompetencia());
        assertNotNull(r.getGeradoEm());
    }

    @Test
    void validaConstraintsDeCriacao() {
        assertThrows(IllegalArgumentException.class, () ->
                new RemessaTce(null, null, "MT_APLIC", "2025", "2025-01", RemessaTce.TipoCarga.MENSAL));
        assertThrows(IllegalArgumentException.class, () ->
                new RemessaTce(1L, null, "", "2025", "2025-01", RemessaTce.TipoCarga.MENSAL));
        assertThrows(IllegalArgumentException.class, () ->
                new RemessaTce(1L, null, "MT_APLIC", "", "2025-01", RemessaTce.TipoCarga.MENSAL));
        assertThrows(IllegalArgumentException.class, () ->
                new RemessaTce(1L, null, "MT_APLIC", "2025", "", RemessaTce.TipoCarga.MENSAL));
        assertThrows(IllegalArgumentException.class, () ->
                new RemessaTce(1L, null, "MT_APLIC", "2025", "2025-01", null));
    }

    @Test
    void cicloDeVidaCompleto() {
        var r = remessaValida();
        r.marcarGerada("abc123hash");
        assertEquals(RemessaTce.Status.GERADA_VALIDADA, r.getStatus());
        assertEquals("abc123hash", r.getHashSha256());

        r.marcarEnviada();
        assertEquals(RemessaTce.Status.ENVIADA, r.getStatus());

        r.registrarProtocolo("PROT-2025-001");
        assertEquals(RemessaTce.Status.ACEITA, r.getStatus());
        assertEquals("PROT-2025-001", r.getProtocolo());
    }

    @Test
    void rejeicaoAposEnvio() {
        var r = remessaValida();
        r.marcarGerada("hash");
        r.marcarEnviada();
        r.rejeitar();
        assertEquals(RemessaTce.Status.REJEITADA, r.getStatus());
    }

    @Test
    void marcarGeradaSemHashLancaExcecao() {
        var r = remessaValida();
        assertThrows(IllegalArgumentException.class, () -> r.marcarGerada(""));
        assertThrows(IllegalArgumentException.class, () -> r.marcarGerada(null));
    }

    @Test
    void transicaoDeStatusInvalidaLancaExcecao() {
        var r = remessaValida();
        // não pode enviar sem gerar
        assertThrows(IllegalStateException.class, r::marcarEnviada);
        // não pode registrar protocolo sem enviar
        assertThrows(IllegalStateException.class, () -> r.registrarProtocolo("X"));
        // não pode rejeitar sem enviar
        assertThrows(IllegalStateException.class, r::rejeitar);
    }

    @Test
    void naoPodemGerarDuasVezes() {
        var r = remessaValida();
        r.marcarGerada("hash1");
        assertThrows(IllegalStateException.class, () -> r.marcarGerada("hash2"));
    }

    // --- CriticaValidacao ---

    @Test
    void criticaValidacaoConstraints() {
        assertThrows(IllegalArgumentException.class, () ->
                new CriticaValidacao("campo", "", CriticaValidacao.Severidade.ERRO, null));
        assertThrows(IllegalArgumentException.class, () ->
                new CriticaValidacao("campo", "msg", null, null));
    }

    @Test
    void criticaValidacaoDadosPreservados() {
        var c = new CriticaValidacao("contaPcasp", "conta inválida",
                CriticaValidacao.Severidade.ERRO, "/api/v1/patrimonio/bens/PAT-001");
        assertEquals("contaPcasp", c.getCampo());
        assertEquals("conta inválida", c.getMensagem());
        assertEquals(CriticaValidacao.Severidade.ERRO, c.getSeveridade());
        assertEquals("/api/v1/patrimonio/bens/PAT-001", c.getLinkCorrecao());
    }

    // --- MapeamentoDominioTce ---

    @Test
    void mapeamentoConstraints() {
        assertThrows(IllegalArgumentException.class, () ->
                new MapeamentoDominioTce("", "2025", "Baixa.Modalidade.DOACAO", "02", null));
        assertThrows(IllegalArgumentException.class, () ->
                new MapeamentoDominioTce("MT_APLIC", "", "Baixa.Modalidade.DOACAO", "02", null));
        assertThrows(IllegalArgumentException.class, () ->
                new MapeamentoDominioTce("MT_APLIC", "2025", "", "02", null));
        assertThrows(IllegalArgumentException.class, () ->
                new MapeamentoDominioTce("MT_APLIC", "2025", "Baixa.Modalidade.DOACAO", "", null));
    }

    @Test
    void mapeamentoDadosPreservados() {
        var m = new MapeamentoDominioTce("MT_APLIC", "2025",
                "Baixa.Modalidade.DOACAO", "02", "Doação");
        assertEquals("MT_APLIC", m.getTceCodigo());
        assertEquals("2025", m.getLayoutVersao());
        assertEquals("Baixa.Modalidade.DOACAO", m.getEnumInterno());
        assertEquals("02", m.getCodigoTce());
        assertEquals("Doação", m.getDescricao());
    }
}
