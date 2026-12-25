package br.com.gmontinny.patrimonio;

import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BemPatrimonialTests {

    private BemPatrimonial bemValido() {
        return new BemPatrimonial("PAT-001", "SER-001", BemPatrimonial.Situacao.ATIVO,
                "obs", null, 1L, 1L, 1L, 1L);
    }

    @Test
    void validaConstraintsDeCriacao() {
        assertThrows(IllegalArgumentException.class, () ->
                new BemPatrimonial("", "s", BemPatrimonial.Situacao.ATIVO, null, null, 1L, 1L, 1L, 1L));
        assertThrows(IllegalArgumentException.class, () ->
                new BemPatrimonial("PAT", "s", null, null, null, 1L, 1L, 1L, 1L));
        assertThrows(IllegalArgumentException.class, () ->
                new BemPatrimonial("PAT", "s", BemPatrimonial.Situacao.ATIVO, null, null, null, 1L, 1L, 1L));
        assertThrows(IllegalArgumentException.class, () ->
                new BemPatrimonial("PAT", "s", BemPatrimonial.Situacao.ATIVO, null, null, 1L, 0L, 1L, 1L));
        assertThrows(IllegalArgumentException.class, () ->
                new BemPatrimonial("PAT", "s", BemPatrimonial.Situacao.ATIVO, null, null, 1L, 1L, 1L, null));
    }

    @Test
    void trimIdESerial() {
        var bem = new BemPatrimonial(" PAT-001 ", " SER-001 ", BemPatrimonial.Situacao.ATIVO,
                null, null, 1L, 1L, 1L, 1L);
        assertEquals("PAT-001", bem.getId());
        assertEquals("SER-001", bem.getSerial());
    }

    @Test
    void baixarMarcaStatusEInativa() {
        var bem = bemValido();
        assertFalse(bem.isStatusBaixa());
        bem.baixar();
        assertTrue(bem.isStatusBaixa());
        assertEquals(BemPatrimonial.Situacao.INATIVO, bem.getSituacao());
    }

    @Test
    void baixaDuplicadaLancaExcecao() {
        var bem = bemValido();
        bem.baixar();
        assertThrows(IllegalStateException.class, bem::baixar);
    }

    @Test
    void transferirAtualizaLocalECoordenada() {
        var bem = bemValido();
        var coord = new CoordenadaGeografica(-15.77, -47.92);
        bem.transferir(2L, coord);
        assertEquals(2L, bem.getLocalId());
        assertEquals(coord, bem.getCoordenada());
    }

    @Test
    void transferirBemBaixadoLancaExcecao() {
        var bem = bemValido();
        bem.baixar();
        assertThrows(IllegalStateException.class, () -> bem.transferir(2L, null));
    }

    @Test
    void alterarBemBaixadoLancaExcecao() {
        var bem = bemValido();
        bem.baixar();
        assertThrows(IllegalStateException.class, () ->
                bem.atualizar(BemPatrimonial.Situacao.ATIVO, null, null, null));
    }

    @Test
    void coordenadaGeograficaValidaLimites() {
        assertThrows(IllegalArgumentException.class, () -> new CoordenadaGeografica(-91.0, 0.0));
        assertThrows(IllegalArgumentException.class, () -> new CoordenadaGeografica(0.0, 181.0));
        assertDoesNotThrow(() -> new CoordenadaGeografica(-90.0, 180.0));
        assertDoesNotThrow(() -> new CoordenadaGeografica(90.0, -180.0));
    }
}
