package br.com.gmontinny.patrimonio;

import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.Transferencia;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class TransferenciaTests {

    private Transferencia transferenciaValida() {
        return new Transferencia(null, 0, "PAT-001", 1L, 2L, null, null,
                LocalDate.now(), "user-uuid-010", null, Transferencia.Situacao.EM_TRANSITO);
    }

    @Test
    void validaConstraintsDeCriacao() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia(null, 0, "", 1L, 2L, null, null, LocalDate.now(), "uid", null, Transferencia.Situacao.EM_TRANSITO));
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia(null, 0, "PAT-001", null, 2L, null, null, LocalDate.now(), "uid", null, Transferencia.Situacao.EM_TRANSITO));
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia(null, 0, "PAT-001", 1L, null, null, null, LocalDate.now(), "uid", null, Transferencia.Situacao.EM_TRANSITO));
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia(null, 0, "PAT-001", 1L, 2L, null, null, null, "uid", null, Transferencia.Situacao.EM_TRANSITO));
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia(null, 0, "PAT-001", 1L, 2L, null, null, LocalDate.now(), null, null, Transferencia.Situacao.EM_TRANSITO));
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia(null, 0, "PAT-001", 1L, 2L, null, null, LocalDate.now(), "", null, Transferencia.Situacao.EM_TRANSITO));
    }

    @Test
    void origemIgualDestinoLancaExcecao() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transferencia(null, 0, "PAT-001", 1L, 1L, null, null,
                        LocalDate.now(), "uid", null, Transferencia.Situacao.EM_TRANSITO));
    }

    @Test
    void trimBemId() {
        var t = new Transferencia(null, 0, " PAT-001 ", 1L, 2L, null, null,
                LocalDate.now(), "user-uuid-010", null, Transferencia.Situacao.EM_TRANSITO);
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
        var t = new Transferencia(null, 0, "PAT-001", 1L, 2L, origem, destino,
                LocalDate.now(), "user-uuid-010", null, Transferencia.Situacao.EM_TRANSITO);
        assertEquals(origem, t.getCoordenadaOrigem());
        assertEquals(destino, t.getCoordenadaDestino());
    }

    @Test
    void dadosPreservados() {
        var data = LocalDate.of(2025, 6, 1);
        var t = new Transferencia(null, 0, "PAT-001", 3L, 7L, null, null,
                data, "user-uuid-042", null, Transferencia.Situacao.EM_TRANSITO);
        assertEquals("PAT-001", t.getBemId());
        assertEquals(3L, t.getLocalOrigemId());
        assertEquals(7L, t.getLocalDestinoId());
        assertEquals(data, t.getData());
        assertEquals("user-uuid-042", t.getUsuarioId());
    }
}
