package br.com.gmontinny.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.*;

class PostGisIT extends AbstractIntegrationTest {

    @Autowired
    DataSource dataSource;

    @Test
    void colunaGeometryExisteEmBemPatrimonial() throws Exception {
        try (var conn = dataSource.getConnection();
             ResultSet rs = conn.getMetaData().getColumns(null, null, "bem_patrimonial", "geom")) {
            assertTrue(rs.next(), "coluna 'geom' deve existir em bem_patrimonial");
        }
    }

    @Test
    void colunaGeometryExisteEmCatalogoLocal() throws Exception {
        try (var conn = dataSource.getConnection();
             ResultSet rs = conn.getMetaData().getColumns(null, null, "catalogo_local", "geom")) {
            assertTrue(rs.next(), "coluna 'geom' deve existir em catalogo_local");
        }
    }

    @Test
    void colunaGeometryExisteEmTransferenciaBem() throws Exception {
        try (var conn = dataSource.getConnection();
             ResultSet rs = conn.getMetaData().getColumns(null, null, "transferencia_bem", "geom_origem")) {
            assertTrue(rs.next(), "coluna 'geom_origem' deve existir em transferencia_bem");
        }
    }

    @Test
    void indiceGistExisteEmBemPatrimonial() throws Exception {
        try (var conn = dataSource.getConnection();
             var stmt = conn.prepareStatement(
                     "SELECT indexname FROM pg_indexes WHERE tablename = 'bem_patrimonial' AND indexname = 'idx_bem_geom'");
             ResultSet rs = stmt.executeQuery()) {
            assertTrue(rs.next(), "índice GIST 'idx_bem_geom' deve existir em bem_patrimonial");
        }
    }

    @Test
    void tabelaRemessaTceExiste() throws Exception {
        try (var conn = dataSource.getConnection();
             ResultSet rs = conn.getMetaData().getTables(null, null, "remessa_tce", new String[]{"TABLE"})) {
            assertTrue(rs.next(), "tabela 'remessa_tce' deve existir");
        }
    }

    @Test
    void tabelaMapeamentoDominioTceExiste() throws Exception {
        try (var conn = dataSource.getConnection();
             ResultSet rs = conn.getMetaData().getTables(null, null, "tce_mapeamento_dominio", new String[]{"TABLE"})) {
            assertTrue(rs.next(), "tabela 'tce_mapeamento_dominio' deve existir");
        }
    }
}
