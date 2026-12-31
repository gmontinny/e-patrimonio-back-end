package br.com.gmontinny.patrimonio;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.application.catalogo.CatalogoStore;
import br.com.gmontinny.application.patrimonio.BemService;
import br.com.gmontinny.application.patrimonio.BemStore;
import br.com.gmontinny.application.patrimonio.MovimentacaoService;
import br.com.gmontinny.application.patrimonio.MovimentacaoStore;
import br.com.gmontinny.domain.catalogo.Local;
import br.com.gmontinny.domain.catalogo.Secretaria;
import br.com.gmontinny.domain.catalogo.Setor;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class Fase20HierarquiaTests {

    @Test
    @DisplayName("Secretaria valida e atualiza unidadeGestoraId mantendo retrocompatibilidade")
    void secretariaUnidadeGestoraId() {
        var s = new Secretaria("Secretaria de Estado de Planejamento e Gestão", "seplag", 10L);
        assertEquals("SEPLAG", s.getSigla());
        assertEquals(10L, s.getUnidadeGestoraId());

        s.alterar("Secretaria de Estado de Fazenda", "sefaz", 20L);
        assertEquals("SEFAZ", s.getSigla());
        assertEquals(20L, s.getUnidadeGestoraId());

        assertThrows(IllegalArgumentException.class,
                () -> new Secretaria("Sec Inválida", "INV", 0L));
        assertThrows(IllegalArgumentException.class,
                () -> s.alterar("Sec Inválida", "INV", -5L));
    }

    @Test
    @DisplayName("CatalogoService aplica filtros em cascata UG → Secretaria → Setor → Local")
    void filtrosEmCascataCatalogo() {
        var store = mock(CatalogoStore.class);
        var service = new CatalogoService(store);

        var sec1 = new Secretaria(1L, 0, "SEPLAG", "SEPLAG", 10L);
        var setor1 = new Setor(2L, 0, "TI", 1L);
        var local1 = new Local(3L, 0, "Sala 101", 2L, null);

        when(store.findSecretariasByUg(10L)).thenReturn(List.of(sec1));
        when(store.findSetoresBySecretaria(1L)).thenReturn(List.of(setor1));
        when(store.findLocaisBySetor(2L)).thenReturn(List.of(local1));

        var secretarias = service.listarSecretariasPorUg(10L);
        assertEquals(1, secretarias.size());
        assertEquals(10L, secretarias.getFirst().getUnidadeGestoraId());
        assertEquals(1, service.listarSetoresPorSecretaria(1L).size());
        assertEquals(1, service.listarLocaisPorSetor(2L).size());

        verify(store).findSecretariasByUg(10L);
        verify(store).findSetoresBySecretaria(1L);
        verify(store).findLocaisBySetor(2L);
    }

    @Test
    @DisplayName("BemService preenche automaticamente unidadeGestoraId via hierarquia do Local e rejeita divergência (422)")
    void bemServiceConsistenciaUgLocal() {
        var bemStore = mock(BemStore.class);
        var movStore = mock(MovimentacaoStore.class);
        var catStore = mock(CatalogoStore.class);
        var service = new BemService(bemStore, movStore, catStore, null);

        when(catStore.findLocal(30L)).thenReturn(Optional.of(new Local(30L, 0, "Sala TI", 20L, null)));
        when(catStore.findSetor(20L)).thenReturn(Optional.of(new Setor(20L, 0, "Setor TI", 10L)));
        when(catStore.findSecretaria(10L)).thenReturn(Optional.of(new Secretaria(10L, 0, "SEPLAG", "SEPLAG", 1L)));

        // 1. UG omitida -> preenchida automaticamente com UG 1 da hierarquia do local
        service.cadastrarBemCompleto("PAT-AUTO", null, BemPatrimonial.Situacao.ATIVO,
                null, null, 1L, 1L, 1L, 30L, null,
                null, "1.2.3.1.1.02.01", BemPatrimonial.TipoIncorporacao.COMPRA,
                LocalDate.now(), null, null, null, null, null, true);

        ArgumentCaptor<BemPatrimonial> captor = ArgumentCaptor.forClass(BemPatrimonial.class);
        verify(bemStore).saveBem(captor.capture());
        assertEquals(1L, captor.getValue().getUnidadeGestoraId(),
                "unidadeGestoraId deve ser preenchida automaticamente a partir da secretaria do local");

        // 2. UG divergente (99 != 1) -> rejeitada com IllegalArgumentException (422)
        assertThrows(IllegalArgumentException.class, () -> service.cadastrarBemCompleto(
                "PAT-DIVERG", null, BemPatrimonial.Situacao.ATIVO,
                null, null, 1L, 1L, 1L, 30L, null,
                99L, "1.2.3.1.1.02.01", BemPatrimonial.TipoIncorporacao.COMPRA,
                LocalDate.now(), null, null, null, null, null, true));
    }

    @Test
    @DisplayName("MovimentacaoService bloqueia transferência de bem para Local pertencente a outra Unidade Gestora (422)")
    void movimentacaoServiceBloqueiaTransferenciaEntreUgsDiferentes() {
        var bemStore = mock(BemStore.class);
        var movStore = mock(MovimentacaoStore.class);
        var catStore = mock(CatalogoStore.class);
        var service = new MovimentacaoService(bemStore, movStore, catStore, null);

        var bem = new BemPatrimonial("PAT-TR-1", 0, null, BemPatrimonial.Situacao.ATIVO, false, null, null,
                1L, 1L, 1L, 30L, null, 1L, "1.2.3.1.1.02.01", null, null, null, null, null, null, true);
        when(bemStore.findBem("PAT-TR-1")).thenReturn(Optional.of(bem));

        // Local 31 -> mesma UG 1 (permitido)
        when(catStore.findLocal(31L)).thenReturn(Optional.of(new Local(31L, 0, "Sala 2", 20L, null)));
        when(catStore.findSetor(20L)).thenReturn(Optional.of(new Setor(20L, 0, "Setor TI", 10L)));
        when(catStore.findSecretaria(10L)).thenReturn(Optional.of(new Secretaria(10L, 0, "SEPLAG", "SEPLAG", 1L)));

        // Local 40 -> outra UG 2 (bloqueado)
        when(catStore.findLocal(40L)).thenReturn(Optional.of(new Local(40L, 0, "Sala SEFAZ", 25L, null)));
        when(catStore.findSetor(25L)).thenReturn(Optional.of(new Setor(25L, 0, "Setor Fiscal", 15L)));
        when(catStore.findSecretaria(15L)).thenReturn(Optional.of(new Secretaria(15L, 0, "SEFAZ", "SEFAZ", 2L)));

        assertThrows(IllegalArgumentException.class,
                () -> service.transferirBem("PAT-TR-1", 40L, null, LocalDate.now(), "user-1"));
        verify(movStore, never()).saveTransferencia(any());

        var t = service.transferirBem("PAT-TR-1", 31L, null, LocalDate.now(), "user-1");
        assertEquals(31L, t.getLocalDestinoId());
        verify(movStore, times(1)).saveTransferencia(any());
    }
}
