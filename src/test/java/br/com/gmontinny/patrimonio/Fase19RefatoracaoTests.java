package br.com.gmontinny.patrimonio;

import br.com.gmontinny.application.patrimonio.*;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.domain.patrimonio.Ente;
import br.com.gmontinny.ports.http.*;
import br.com.gmontinny.ports.http.patrimonio.BemImovelController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class Fase19RefatoracaoTests {

    @Test
    @DisplayName("HateoasPageBuilder.toPagedModelSlice gera PagedModel para consultas paginadas no banco com filtro statusBaixa")
    void paginacaoServerSideBensComStatusBaixa() {
        var req = new MockHttpServletRequest("GET", "/api/v1/patrimonio/bens");
        req.setServerName("localhost");
        req.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
        try {
            var bemStore = mock(BemStore.class);
            var movStore = mock(MovimentacaoStore.class);
            var bemService = new BemService(bemStore, movStore);

            var bem = new BemPatrimonial("PAT-1", 0, "SN-1", BemPatrimonial.Situacao.ATIVO,
                    false, "Notebook", null, 1L, 1L, 1L, 1L, null);
            var filtros = new BemStore.FiltrosBem(1L, null, null, null, "ATIVO", false, null, "PAT");
            when(bemStore.findBensPaginado(filtros, 1, 10, "id,asc"))
                    .thenReturn(new BemStore.PaginaBens(List.of(bem), 25L));

            var pagina = bemService.listarBensPaginado(filtros, 1, 10, "id,asc");
            assertEquals(1, pagina.itens().size());
            assertEquals(25L, pagina.totalElements());

            var paged = HateoasPageBuilder.toPagedModelSlice(
                    pagina.itens(), pagina.totalElements(), 1, 10, "id,asc",
                    Map.of("statusBaixa", false, "unidadeGestoraId", 1L));

            assertNotNull(paged.getMetadata());
            assertEquals(25L, paged.getMetadata().getTotalElements());
            assertEquals(3L, paged.getMetadata().getTotalPages());
            assertEquals(1L, paged.getMetadata().getNumber());
            assertTrue(paged.getLink("first").isPresent());
            assertTrue(paged.getLink("prev").isPresent());
            assertTrue(paged.getLink("self").isPresent());
            assertTrue(paged.getLink("next").isPresent());
            assertTrue(paged.getLink("last").isPresent());
            assertTrue(paged.getLink("self").get().getHref().contains("statusBaixa=false"));
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    @DisplayName("BemImovelController recebe ObjectMapper via construtor (sem campo static final)")
    void bemImovelControllerInjetaObjectMapper() {
        boolean temStaticObjectMapper = Arrays.stream(BemImovelController.class.getDeclaredFields())
                .anyMatch(f -> f.getType().equals(ObjectMapper.class) && Modifier.isStatic(f.getModifiers()));
        assertFalse(temStaticObjectMapper, "BemImovelController não deve manter ObjectMapper estático");

        var imovelService = mock(BemImovelService.class);
        var controller = new BemImovelController(imovelService, new ObjectMapper());
        assertNotNull(controller);
    }

    @Test
    @DisplayName("Controllers de identidade desmembrados são públicos com construtores públicos (SpringDoc/CGLIB)")
    void controllersIdentidadeCoesosEPublicos() {
        for (Class<?> clazz : List.of(
                AccountController.class,
                RoleController.class,
                RecursoController.class,
                PermissaoController.class)) {
            assertTrue(Modifier.isPublic(clazz.getModifiers()), clazz.getSimpleName() + " deve ser public");
            assertTrue(Arrays.stream(clazz.getConstructors()).allMatch(c -> Modifier.isPublic(c.getModifiers())),
                    clazz.getSimpleName() + " deve ter construtor public");
        }
    }

    @Test
    @DisplayName("Serviços coesos DDD operam diretamente sobre portas de subdomínio isoladas")
    void servicosCoesosComPortasIsoladas() {
        var enteStore = mock(EnteStore.class);
        var enteService = new EnteService(enteStore);
        var ente = new Ente(1L, 0, "Governo do Estado de Mato Grosso", "MT", "51",
                Ente.Esfera.ESTADUAL, "03.507.415/0001-44");
        when(enteStore.saveEnte(any(Ente.class))).thenReturn(ente);

        var criado = enteService.criarEnte("Governo do Estado de Mato Grosso", "MT", "51",
                Ente.Esfera.ESTADUAL, "03.507.415/0001-44");
        assertEquals("MT", criado.getUf());
        verify(enteStore, times(1)).saveEnte(any(Ente.class));
    }
}
