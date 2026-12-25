package br.com.gmontinny.patrimonio;

import br.com.gmontinny.domain.patrimonio.Baixa;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class BaixaTests {

    private Baixa baixaValida() {
        return new Baixa("PAT-001", LocalDate.now(), LocalTime.now(), 10L);
    }

    @Test
    void validaConstraintsDeCriacao() {
        assertThrows(IllegalArgumentException.class, () ->
                new Baixa("", LocalDate.now(), LocalTime.now(), 10L));
        assertThrows(IllegalArgumentException.class, () ->
                new Baixa("PAT-001", null, LocalTime.now(), 10L));
        assertThrows(IllegalArgumentException.class, () ->
                new Baixa("PAT-001", LocalDate.now(), null, 10L));
        assertThrows(IllegalArgumentException.class, () ->
                new Baixa("PAT-001", LocalDate.now(), LocalTime.now(), null));
        assertThrows(IllegalArgumentException.class, () ->
                new Baixa("PAT-001", LocalDate.now(), LocalTime.now(), 0L));
    }

    @Test
    void trimBemId() {
        var b = new Baixa(" PAT-001 ", LocalDate.now(), LocalTime.now(), 10L);
        assertEquals("PAT-001", b.getBemId());
    }

    @Test
    void dadosPreservados() {
        var data = LocalDate.of(2025, 6, 1);
        var hora = LocalTime.of(14, 30);
        var b = new Baixa("PAT-001", data, hora, 42L);
        assertEquals("PAT-001", b.getBemId());
        assertEquals(data, b.getData());
        assertEquals(hora, b.getHora());
        assertEquals(42L, b.getUsuarioId());
    }

    @Test
    void bemBaixadoNaoPodeSerTransferido() {
        var bem = new BemPatrimonial("PAT-001", null, BemPatrimonial.Situacao.ATIVO,
                null, null, 1L, 1L, 1L, 1L);
        bem.baixar();
        assertThrows(IllegalStateException.class, () -> bem.transferir(2L, null));
    }

    @Test
    void bemBaixadoNaoPodeSerAlterado() {
        var bem = new BemPatrimonial("PAT-001", null, BemPatrimonial.Situacao.ATIVO,
                null, null, 1L, 1L, 1L, 1L);
        bem.baixar();
        assertThrows(IllegalStateException.class, () ->
                bem.atualizar(BemPatrimonial.Situacao.ATIVO, null, null, null));
    }

    @Test
    void baixaDuplicadaNoAgregadoLancaExcecao() {
        var bem = new BemPatrimonial("PAT-001", null, BemPatrimonial.Situacao.ATIVO,
                null, null, 1L, 1L, 1L, 1L);
        bem.baixar();
        assertThrows(IllegalStateException.class, bem::baixar);
    }
}
