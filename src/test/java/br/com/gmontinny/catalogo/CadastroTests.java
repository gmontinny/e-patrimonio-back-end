package br.com.gmontinny.catalogo;

import br.com.gmontinny.domain.catalogo.Local;
import br.com.gmontinny.domain.catalogo.Material;
import br.com.gmontinny.domain.catalogo.Modelo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CadastroTests {
    @Test
    void validaDescricoesEReferencias() {
        assertThrows(IllegalArgumentException.class, () -> new Material(" ", 1L));
        assertThrows(IllegalArgumentException.class, () -> new Modelo("x".repeat(256), 1L));
        assertThrows(IllegalArgumentException.class, () -> new Material("material", null));
        assertThrows(IllegalArgumentException.class, () -> new Modelo("modelo", 0L));
        assertThrows(IllegalArgumentException.class, () -> new Local("local", -1L));
        assertEquals("local", new Local(" local ", null).getDescricao());
        assertEquals(1L, new Material("material", 1L).getSubgrupoId());
        assertEquals(2L, new Modelo("modelo", 2L).getMarcaId());
    }

    @Test
    void preservaEstadoAoReconstituirERejeitaAlteracaoInvalida() {
        Material material = new Material(7L, 3, " material ", 2L);
        assertEquals(7L, material.getId());
        assertEquals(3, material.getVersion());
        assertThrows(IllegalArgumentException.class, () -> material.alterarDescricao(" "));
        assertEquals("material", material.getDescricao());
        material.alterarDescricao(" novo ");
        assertEquals("novo", material.getDescricao());
        assertThrows(IllegalArgumentException.class, () -> new Modelo(0L, 0, "modelo", 1L));
        assertThrows(IllegalArgumentException.class, () -> new Local(1L, -1, "local", null));
        assertThrows(IllegalArgumentException.class, () -> new Modelo(1L, 0, "modelo", null));
        assertNull(new Local(1L, 0, "local", null).getSetorId());
    }
}