package br.com.gmontinny.infrastructure.persistence.patrimonio;

import br.com.gmontinny.application.patrimonio.BemStore;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.BemAnexo;
import br.com.gmontinny.domain.patrimonio.BemImovel;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Repository
@Primary
@Transactional
public class JpaBemStore implements BemStore {

    private final EntityManager em;
    private volatile Boolean postgresCache;

    public JpaBemStore(EntityManager em) {
        this.em = em;
    }

    boolean isPostgreSql() {
        Boolean cached = postgresCache;
        if (cached != null) return cached;
        boolean pg = em.unwrap(org.hibernate.Session.class).doReturningWork(conn ->
                conn.getMetaData().getDatabaseProductName().toLowerCase().contains("postgresql"));
        postgresCache = pg;
        return pg;
    }

    private void syncBemGeom(String bemId, CoordenadaGeografica coord) {
        if (!isPostgreSql()) return;
        if (coord != null) {
            em.createNativeQuery(
                    "UPDATE bem_patrimonial SET geom = ST_SetSRID(ST_MakePoint(:lon, :lat), 4326) WHERE id = :id")
                    .setParameter("lon", coord.longitude())
                    .setParameter("lat", coord.latitude())
                    .setParameter("id", bemId)
                    .executeUpdate();
        } else {
            em.createNativeQuery("UPDATE bem_patrimonial SET geom = NULL WHERE id = :id")
                    .setParameter("id", bemId)
                    .executeUpdate();
        }
    }

    @Override
    public Optional<BemPatrimonial> findBem(String id) {
        return Optional.ofNullable(em.find(BemPatrimonialEntity.class, id)).map(this::toDomain);
    }

    @Override
    public List<BemPatrimonial> findAllBens() {
        return em.createQuery("select b from BemPatrimonialEntity b", BemPatrimonialEntity.class)
                .getResultList().stream().map(this::toDomain).toList();
    }

    @Override
    public PaginaBens findBensPaginado(FiltrosBem f, int page, int size, String sort) {
        var where = new StringBuilder(" WHERE 1=1");
        var params = new LinkedHashMap<String, Object>();

        if (f.unidadeGestoraId() != null) {
            where.append(" AND b.unidadeGestoraId = :ugId");
            params.put("ugId", f.unidadeGestoraId());
        }
        if (f.localId() != null) {
            where.append(" AND b.localId = :localId");
            params.put("localId", f.localId());
        }
        if (f.setorId() != null) {
            where.append(" AND b.localId IN (SELECT l.id FROM LocalEntity l WHERE l.setorId = :setorId)");
            params.put("setorId", f.setorId());
        }
        if (f.secretariaId() != null) {
            where.append(" AND b.localId IN (SELECT l.id FROM LocalEntity l WHERE l.setorId IN" +
                    " (SELECT s.id FROM SetorEntity s WHERE s.secretariaId = :secretariaId))");
            params.put("secretariaId", f.secretariaId());
        }
        if (f.situacao() != null && !f.situacao().isBlank()) {
            where.append(" AND b.situacao = :situacao");
            params.put("situacao", f.situacao().trim().toUpperCase(Locale.ROOT));
        }
        if (f.statusBaixa() != null) {
            where.append(" AND b.statusBaixa = :statusBaixa");
            params.put("statusBaixa", f.statusBaixa());
        }
        if (f.contaPcasp() != null && !f.contaPcasp().isBlank()) {
            where.append(" AND LOWER(b.contaPcasp) = :pcasp");
            params.put("pcasp", f.contaPcasp().trim().toLowerCase(Locale.ROOT));
        }
        if (f.busca() != null && !f.busca().isBlank()) {
            where.append(" AND (LOWER(b.id) LIKE :busca OR LOWER(b.serial) LIKE :busca" +
                    " OR LOWER(b.observacao) LIKE :busca OR LOWER(b.notaFiscal) LIKE :busca)");
            params.put("busca", "%" + f.busca().trim().toLowerCase(Locale.ROOT) + "%");
        }

        String orderBy = resolveOrderBy(sort);
        String baseJpql = "FROM BemPatrimonialEntity b" + where;

        var countQ = em.createQuery("SELECT COUNT(b) " + baseJpql, Long.class);
        params.forEach(countQ::setParameter);
        long total = countQ.getSingleResult();

        var dataQ = em.createQuery("SELECT b " + baseJpql + orderBy, BemPatrimonialEntity.class);
        params.forEach(dataQ::setParameter);
        dataQ.setFirstResult(page * size);
        dataQ.setMaxResults(size);

        var itens = dataQ.getResultList().stream().map(this::toDomain).toList();
        return new PaginaBens(itens, total);
    }

    private static String resolveOrderBy(String sort) {
        if (sort == null || sort.isBlank()) return " ORDER BY b.id ASC";
        String[] parts = sort.trim().split(",");
        String field = parts[0].trim();
        String dir = parts.length > 1 && "desc".equalsIgnoreCase(parts[1].trim()) ? "DESC" : "ASC";
        String col = switch (field) {
            case "situacao" -> "b.situacao";
            case "statusBaixa" -> "b.statusBaixa";
            case "contaPcasp" -> "b.contaPcasp";
            case "dataAquisicao" -> "b.dataAquisicao";
            default -> "b.id";
        };
        return " ORDER BY " + col + " " + dir;
    }

    @Override
    public boolean existsBem(String id) {
        return em.find(BemPatrimonialEntity.class, id) != null;
    }

    @Override
    public boolean existsSerial(String serial) {
        if (serial == null || serial.isBlank()) return false;
        return !em.createQuery(
                "select 1 from BemPatrimonialEntity b where b.serial = :s", Integer.class)
                .setParameter("s", serial).setMaxResults(1).getResultList().isEmpty();
    }

    @Override
    public void saveBem(BemPatrimonial bem) {
        var e = new BemPatrimonialEntity();
        copyToEntity(bem, e);
        em.persist(e);
        em.flush();
        syncBemGeom(bem.getId(), bem.getCoordenada());
    }

    @Override
    public void updateBem(BemPatrimonial bem, int expectedVersion) {
        var e = require(em.find(BemPatrimonialEntity.class, bem.getId()));
        if (e.version != expectedVersion) throw new OptimisticLockException();
        copyToEntity(bem, e);
        em.flush();
        syncBemGeom(bem.getId(), bem.getCoordenada());
    }

    @Override
    public void deleteBem(String id, int expectedVersion) {
        var e = require(em.find(BemPatrimonialEntity.class, id));
        if (e.version != expectedVersion) throw new OptimisticLockException();
        em.remove(e);
    }

    @Override
    public List<BemPatrimonial> findBensByUg(Long ugId) {
        return em.createQuery(
                "select b from BemPatrimonialEntity b where b.unidadeGestoraId = :ugId",
                BemPatrimonialEntity.class)
                .setParameter("ugId", ugId).getResultList().stream()
                .map(this::toDomain).toList();
    }

    @Override
    public void updateBemImagem(String bemId, String imagemKey) {
        var e = require(em.find(BemPatrimonialEntity.class, bemId));
        e.imagem = imagemKey;
    }

    @Override
    public void updateBemDepreciavel(String bemId, boolean depreciavel) {
        var e = require(em.find(BemPatrimonialEntity.class, bemId));
        e.depreciavel = depreciavel;
        em.flush();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<BemProximo> findBensProximos(double lat, double lon, double raioMetros) {
        if (isPostgreSql()) {
            List<Object[]> rows = em.createNativeQuery(
                    "SELECT b.id, ST_Distance(b.geom::geography, ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography) AS dist " +
                    "FROM bem_patrimonial b " +
                    "WHERE b.geom IS NOT NULL " +
                    "AND ST_DWithin(b.geom::geography, ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography, :raio) " +
                    "ORDER BY dist ASC")
                    .setParameter("lon", lon)
                    .setParameter("lat", lat)
                    .setParameter("raio", raioMetros)
                    .getResultList();
            List<BemProximo> result = new ArrayList<>();
            for (Object[] r : rows) {
                findBem((String) r[0]).ifPresent(b -> result.add(new BemProximo(b, ((Number) r[1]).doubleValue())));
            }
            return result;
        }
        return findAllBens().stream()
                .filter(b -> b.getCoordenada() != null)
                .map(b -> new BemProximo(b, haversineMetros(lat, lon, b.getCoordenada().latitude(), b.getCoordenada().longitude())))
                .filter(bp -> bp.distanciaMetros() <= raioMetros)
                .sorted(Comparator.comparingDouble(BemProximo::distanciaMetros))
                .toList();
    }

    // --- Anexos (Fase 14) ---

    @Override
    public BemAnexo saveAnexo(BemAnexo anexo) {
        var e = new BemAnexoEntity();
        e.setBemId(anexo.getBemId());
        e.setTipoAnexo(anexo.getTipoAnexo().name());
        e.setDescricao(anexo.getDescricao());
        e.setObjectKey(anexo.getObjectKey());
        e.setNomeOriginal(anexo.getNomeOriginal());
        e.setContentType(anexo.getContentType());
        e.setTamanhoBytes(anexo.getTamanhoBytes());
        e.setSha256(anexo.getSha256());
        e.setUploadedBy(anexo.getUploadedBy());
        e.setUploadedAt(anexo.getUploadedAt());
        em.persist(e);
        em.flush();
        return toDomainAnexo(e);
    }

    @Override
    public Optional<BemAnexo> findAnexo(Long anexoId) {
        return Optional.ofNullable(em.find(BemAnexoEntity.class, anexoId))
                .map(this::toDomainAnexo);
    }

    @Override
    public List<BemAnexo> findAnexosByBem(String bemId) {
        return em.createQuery(
                "select a from BemAnexoEntity a where a.bemId = :bemId order by a.uploadedAt asc, a.id asc",
                BemAnexoEntity.class)
                .setParameter("bemId", bemId)
                .getResultList().stream()
                .map(this::toDomainAnexo)
                .toList();
    }

    @Override
    public void deleteAnexo(Long anexoId, int expectedVersion) {
        var e = em.find(BemAnexoEntity.class, anexoId);
        if (e == null) throw new IllegalArgumentException("anexo não encontrado");
        if (e.getVersion() != expectedVersion) throw new OptimisticLockException();
        em.remove(e);
    }

    @Override
    public boolean existsAnexoByBemAndTipo(String bemId, BemAnexo.TipoAnexo tipo) {
        Long count = em.createQuery(
                "select count(a) from BemAnexoEntity a where a.bemId = :bemId and a.tipoAnexo = :tipo",
                Long.class)
                .setParameter("bemId", bemId)
                .setParameter("tipo", tipo.name())
                .getSingleResult();
        return count != null && count > 0;
    }

    // --- Bens Imóveis + PostGIS MultiPolygon (Fase 15) ---

    @Override
    public BemImovel saveImovel(BemImovel imovel) {
        var e = new BemImovelEntity();
        copyImovelToEntity(imovel, e);
        em.persist(e);
        em.flush();
        if (imovel.getGeometriaGeoJson() != null && !imovel.getGeometriaGeoJson().isBlank()) {
            return updateImovelGeometria(imovel.getBemId(), imovel.getGeometriaGeoJson());
        }
        return toDomainImovel(e);
    }

    @Override
    public BemImovel updateImovel(BemImovel imovel, int expectedVersion) {
        var e = em.find(BemImovelEntity.class, imovel.getBemId());
        if (e == null) throw new IllegalArgumentException("bem imóvel não encontrado: " + imovel.getBemId());
        if (e.getVersion() != expectedVersion) throw new OptimisticLockException();
        copyImovelToEntity(imovel, e);
        em.flush();
        if (imovel.getGeometriaGeoJson() != null && !imovel.getGeometriaGeoJson().isBlank()) {
            return updateImovelGeometria(imovel.getBemId(), imovel.getGeometriaGeoJson());
        }
        return toDomainImovel(e);
    }

    @Override
    public Optional<BemImovel> findImovel(String bemId) {
        return Optional.ofNullable(em.find(BemImovelEntity.class, bemId)).map(this::toDomainImovel);
    }

    @Override
    public List<BemImovel> findAllImoveis() {
        return em.createQuery("select i from BemImovelEntity i order by i.bemId asc", BemImovelEntity.class)
                .getResultList().stream().map(this::toDomainImovel).toList();
    }

    @Override
    public BemImovel updateImovelGeometria(String bemId, String geoJson) {
        var e = em.find(BemImovelEntity.class, bemId);
        if (e == null) throw new IllegalArgumentException("bem imóvel não encontrado: " + bemId);
        e.setGeometriaGeoJson(geoJson);
        if (isPostgreSql()) {
            Boolean valid = (Boolean) em.createNativeQuery(
                    "SELECT ST_IsValid(ST_Multi(ST_SetSRID(ST_GeomFromGeoJSON(:geojson), 4326)))")
                    .setParameter("geojson", geoJson)
                    .getSingleResult();
            if (!Boolean.TRUE.equals(valid)) {
                throw new IllegalArgumentException("Geometria GeoJSON inválida segundo PostGIS ST_IsValid.");
            }
            em.createNativeQuery(
                    "UPDATE bem_imovel SET geom = ST_Multi(ST_SetSRID(ST_GeomFromGeoJSON(:geojson), 4326)), " +
                    "area_geodesica_m2 = ROUND(CAST(ST_Area(ST_Multi(ST_SetSRID(ST_GeomFromGeoJSON(:geojson), 4326))::geography) AS numeric), 2), " +
                    "geometria_geojson = ST_AsGeoJSON(ST_Multi(ST_SetSRID(ST_GeomFromGeoJSON(:geojson), 4326))) " +
                    "WHERE bem_id = :bemId")
                    .setParameter("geojson", geoJson)
                    .setParameter("bemId", bemId)
                    .executeUpdate();
            em.flush();
            em.refresh(e);
        } else {
            em.flush();
        }
        return toDomainImovel(e);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<SobreposicaoImovel> findSobreposicoesImovel(String bemId) {
        if (!isPostgreSql()) {
            return List.of();
        }
        List<Object[]> rows = em.createNativeQuery(
                "SELECT b.bem_id, b.matricula_cartorio, b.endereco_completo, " +
                "ROUND(CAST(ST_Area(ST_Intersection(a.geom, b.geom)::geography) AS numeric), 2) AS area_intersecao " +
                "FROM bem_imovel a " +
                "JOIN bem_imovel b ON b.bem_id <> a.bem_id " +
                "WHERE a.bem_id = :bemId " +
                "AND a.geom IS NOT NULL AND b.geom IS NOT NULL " +
                "AND (ST_Intersects(a.geom, b.geom) OR ST_Overlaps(a.geom, b.geom)) " +
                "AND ST_Area(ST_Intersection(a.geom, b.geom)::geography) > 0.01 " +
                "ORDER BY area_intersecao DESC")
                .setParameter("bemId", bemId)
                .getResultList();
        List<SobreposicaoImovel> result = new ArrayList<>();
        for (Object[] r : rows) {
            result.add(new SobreposicaoImovel(
                    (String) r[0],
                    (String) r[1],
                    (String) r[2],
                    r[3] != null ? new BigDecimal(r[3].toString()).setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO));
        }
        return result;
    }

    // --- Helpers ---

    private static double haversineMetros(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private BemPatrimonial toDomain(BemPatrimonialEntity e) {
        var coord = (e.coordenadaLat != null && e.coordenadaLon != null)
                ? new CoordenadaGeografica(e.coordenadaLat, e.coordenadaLon) : null;
        var bem = new BemPatrimonial(e.id, (int) e.version, e.serial,
                BemPatrimonial.Situacao.valueOf(e.situacao),
                e.statusBaixa, e.observacao, e.imagem,
                e.materialId, e.modeloId, e.fornecedorId, e.localId, coord,
                e.unidadeGestoraId, e.contaPcasp,
                e.tipoIncorporacao != null ? BemPatrimonial.TipoIncorporacao.valueOf(e.tipoIncorporacao) : null,
                e.dataAquisicao, e.numeroEmpenho, e.notaFiscal, e.processoAdministrativo,
                e.estadoConservacao != null ? BemPatrimonial.EstadoConservacao.valueOf(e.estadoConservacao) : null,
                e.depreciavel);
        if (e.classificacaoInservibilidade != null) {
            bem.classificarInservibilidade(BemPatrimonial.ClassificacaoInservibilidade.valueOf(e.classificacaoInservibilidade));
        }
        return bem;
    }

    private void copyToEntity(BemPatrimonial b, BemPatrimonialEntity e) {
        e.id = b.getId();
        e.serial = b.getSerial();
        e.situacao = b.getSituacao().name();
        e.statusBaixa = b.isStatusBaixa();
        e.observacao = b.getObservacao();
        e.imagem = b.getImagem();
        e.materialId = b.getMaterialId();
        e.modeloId = b.getModeloId();
        e.fornecedorId = b.getFornecedorId();
        e.localId = b.getLocalId();
        e.unidadeGestoraId = b.getUnidadeGestoraId();
        e.contaPcasp = b.getContaPcasp();
        e.tipoIncorporacao = b.getTipoIncorporacao() != null ? b.getTipoIncorporacao().name() : null;
        e.dataAquisicao = b.getDataAquisicao();
        e.numeroEmpenho = b.getNumeroEmpenho();
        e.notaFiscal = b.getNotaFiscal();
        e.processoAdministrativo = b.getProcessoAdministrativo();
        e.estadoConservacao = b.getEstadoConservacao() != null ? b.getEstadoConservacao().name() : null;
        e.classificacaoInservibilidade = b.getClassificacaoInservibilidade() != null
                ? b.getClassificacaoInservibilidade().name() : null;
        e.depreciavel = b.isDepreciavel();
        if (b.getCoordenada() != null) {
            e.coordenadaLat = b.getCoordenada().latitude();
            e.coordenadaLon = b.getCoordenada().longitude();
        } else {
            e.coordenadaLat = null;
            e.coordenadaLon = null;
        }
    }

    private static BemPatrimonialEntity require(BemPatrimonialEntity e) {
        if (e == null) throw new IllegalArgumentException("bem patrimonial não encontrado");
        return e;
    }

    private BemAnexo toDomainAnexo(BemAnexoEntity e) {
        return new BemAnexo(
                e.getId(), (int) e.getVersion(), e.getBemId(),
                BemAnexo.TipoAnexo.valueOf(e.getTipoAnexo()),
                e.getDescricao(), e.getObjectKey(), e.getNomeOriginal(),
                e.getContentType(), e.getTamanhoBytes(), e.getSha256(),
                e.getUploadedBy(), e.getUploadedAt());
    }

    private void copyImovelToEntity(BemImovel i, BemImovelEntity e) {
        e.setBemId(i.getBemId());
        e.setTipoImovel(i.getTipoImovel().name());
        e.setMatriculaCartorio(i.getMatriculaCartorio());
        e.setCartorioRegistro(i.getCartorioRegistro());
        e.setComarca(i.getComarca());
        e.setInscricaoImobiliaria(i.getInscricaoImobiliaria());
        e.setCodigoCar(i.getCodigoCar());
        e.setCodigoSigef(i.getCodigoSigef());
        e.setSituacaoFundiaria(i.getSituacaoFundiaria().name());
        e.setEnderecoCompleto(i.getEnderecoCompleto());
        e.setMunicipioIbge(i.getMunicipioIbge());
        e.setAreaTerrenoM2(i.getAreaTerrenoM2());
        e.setAreaConstruidaM2(i.getAreaConstruidaM2());
        if (i.getAreaGeodesicaM2() != null) e.setAreaGeodesicaM2(i.getAreaGeodesicaM2());
        if (i.getGeometriaGeoJson() != null) e.setGeometriaGeoJson(i.getGeometriaGeoJson());
    }

    private BemImovel toDomainImovel(BemImovelEntity e) {
        return new BemImovel(
                e.getBemId(), (int) e.getVersion(),
                BemImovel.TipoImovel.valueOf(e.getTipoImovel()),
                e.getMatriculaCartorio(), e.getCartorioRegistro(), e.getComarca(),
                e.getInscricaoImobiliaria(), e.getCodigoCar(), e.getCodigoSigef(),
                BemImovel.SituacaoFundiaria.valueOf(e.getSituacaoFundiaria()),
                e.getEnderecoCompleto(), e.getMunicipioIbge(),
                e.getAreaTerrenoM2(), e.getAreaConstruidaM2(),
                e.getAreaGeodesicaM2(), e.getGeometriaGeoJson());
    }
}
