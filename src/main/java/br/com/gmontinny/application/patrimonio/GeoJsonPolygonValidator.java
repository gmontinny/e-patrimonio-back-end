package br.com.gmontinny.application.patrimonio;

import org.locationtech.jts.geom.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * Valida geometrias GeoJSON {@code Polygon} ou {@code MultiPolygon} em WGS 84 (SRID 4326)
 * usando JTS ({@code isValid()}) antes da persistência no PostGIS.
 */
public final class GeoJsonPolygonValidator {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final GeometryFactory GF = new GeometryFactory(new PrecisionModel(), 4326);

    private GeoJsonPolygonValidator() {}

    public static MultiPolygon validarENormalizar(String geoJson) {
        if (geoJson == null || geoJson.isBlank()) {
            throw new IllegalArgumentException("Geometria GeoJSON obrigatória.");
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(geoJson);
        } catch (Exception e) {
            throw new IllegalArgumentException("GeoJSON malformado: " + e.getMessage());
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("GeoJSON deve ser um objeto JSON.");
        }
        // Aceita tanto Geometry direta quanto Feature com campo geometry
        if ("Feature".equalsIgnoreCase(root.path("type").asString(""))) {
            root = root.path("geometry");
        }
        String type = root.path("type").asString("");
        JsonNode coords = root.path("coordinates");
        if (!coords.isArray() || coords.isEmpty()) {
            throw new IllegalArgumentException("GeoJSON sem array 'coordinates' válido.");
        }

        MultiPolygon mp;
        if ("Polygon".equalsIgnoreCase(type)) {
            Polygon poly = parsePolygon(coords);
            mp = GF.createMultiPolygon(new Polygon[]{poly});
        } else if ("MultiPolygon".equalsIgnoreCase(type)) {
            List<Polygon> polys = new ArrayList<>();
            for (JsonNode polyNode : coords) {
                polys.add(parsePolygon(polyNode));
            }
            mp = GF.createMultiPolygon(polys.toArray(Polygon[]::new));
        } else {
            throw new IllegalArgumentException(
                    "Tipo GeoJSON inválido: '" + type + "'. Esperado 'Polygon' ou 'MultiPolygon'.");
        }

        if (!mp.isValid()) {
            throw new IllegalArgumentException("Geometria Polygon/MultiPolygon inválida (autointerseção ou anel inválido).");
        }
        return mp;
    }

    public static String extrairGeometryJson(String geoJson) {
        try {
            JsonNode root = MAPPER.readTree(geoJson);
            if ("Feature".equalsIgnoreCase(root.path("type").asString(""))) {
                return MAPPER.writeValueAsString(root.path("geometry"));
            }
            return MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            throw new IllegalArgumentException("GeoJSON malformado: " + e.getMessage());
        }
    }

    private static Polygon parsePolygon(JsonNode polyNode) {
        if (!polyNode.isArray() || polyNode.isEmpty()) {
            throw new IllegalArgumentException("Polígono GeoJSON deve conter ao menos um anel exterior.");
        }
        LinearRing shell = parseRing(polyNode.get(0));
        LinearRing[] holes = new LinearRing[polyNode.size() - 1];
        for (int i = 1; i < polyNode.size(); i++) {
            holes[i - 1] = parseRing(polyNode.get(i));
        }
        return GF.createPolygon(shell, holes);
    }

    private static LinearRing parseRing(JsonNode ringNode) {
        if (!ringNode.isArray() || ringNode.size() < 4) {
            throw new IllegalArgumentException("Anel do polígono deve ter ao menos 4 coordenadas.");
        }
        Coordinate[] pts = new Coordinate[ringNode.size()];
        for (int i = 0; i < ringNode.size(); i++) {
            JsonNode pt = ringNode.get(i);
            if (!pt.isArray() || pt.size() < 2) {
                throw new IllegalArgumentException("Coordenada GeoJSON inválida (esperado [lon, lat]).");
            }
            double lon = pt.get(0).asDouble(Double.NaN);
            double lat = pt.get(1).asDouble(Double.NaN);
            if (Double.isNaN(lon) || Double.isNaN(lat) || lon < -180.0 || lon > 180.0 || lat < -90.0 || lat > 90.0) {
                throw new IllegalArgumentException("Coordenada fora dos limites WGS 84: [" + lon + ", " + lat + "]");
            }
            pts[i] = new Coordinate(lon, lat);
        }
        if (!pts[0].equals2D(pts[pts.length - 1])) {
            throw new IllegalArgumentException("Anel do polígono deve ser fechado (primeira coordenada igual à última).");
        }
        return GF.createLinearRing(pts);
    }
}
