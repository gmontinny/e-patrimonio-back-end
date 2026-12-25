package br.com.gmontinny.patrimonio;

import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.Transferencia;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class TransferenciaTests {

    private Transferencia transferenciaValida() {
        return new Transferencia("PAT-001", 1L, 2L, null, null, LocalDate.now(), 10L);
    }

    @Test
    void validaConstraintsDeCriacao() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia("", 1L, 2L, null, null, LocalDate.now(), 10L));
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia("PAT-001", null, 2L, null, null, LocalDate.now(), 10L));
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia("PAT-001", 1L, null, null, null, LocalDate.now(), 10L));
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia("PAT-001", 1L, 2L, null, null, null, 10L));
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia("PAT-001", 1L, 2L, null, null, LocalDate.now(), null));
    }

    @Test
    void origemIgualDestinoLancaExcecao() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia("PAT-001", 1L, 1L, null, null, LocalDate.now(), 10L));
    }

    @Test
    void trimBemId() {
        var t = new Transferencia(" PAT-001 ", 1L, 2L, null, null, LocalDate.now(), 10L);
        assertEquals("PAT-001", t.getBemId());
    }

    @Test
    void coordenadasOpcionais() {
        var t = transferenciaValida();
        assertNull(t.getCoordenadaOrigem());
        assertNull(t.getCoordenadaDestino());
    }

    @Test
    void coordenadasPreenchidas() {
        var origem = new CoordenadaGeografica(-15.77, -47.92);
        var destino = new CoordenadaGeografica(-23.55, -46.63);
        var t = new Transferencia("PAT-001", 1L, 2L, origem, destino, LocalDate.now(), 10L);
        assertEquals(origem, t.getCoordenadaOrigem());
        assertEquals(destino, t.getCoordenadaDestino());
    }

    @Test
    void dadosPreservados() {
        var data = LocalDate.of(2025, 6, 1);
        var t = new Transferencia("PAT-001", 3L, 7L, null, null, data, 42L);
        assertEquals("PAT-001", t.getBemId());
        assertEquals(3L, t.getLocalOrigemId());
        assertEquals(7L, t.getLocalDestinoId());
        assertEquals(data, t.getData());
        assertEquals(42L, t.getUsuarioId());
    }
}
