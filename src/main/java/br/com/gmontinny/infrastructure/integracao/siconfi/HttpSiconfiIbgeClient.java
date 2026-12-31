package br.com.gmontinny.infrastructure.integracao.siconfi;

import br.com.gmontinny.application.patrimonio.SiconfiIbgeClient;
import br.com.gmontinny.domain.patrimonio.Ente;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.*;

/**
 * Adaptador HTTP para consulta oficial de entes públicos via:
 * - SICONFI (Tesouro Nacional): https://apidatalake.tesouro.gov.br/ords/siconfi/tt/entes
 * - IBGE Localidades: https://servicodados.ibge.gov.br/api/v1/localidades
 */
@Component
public class HttpSiconfiIbgeClient implements SiconfiIbgeClient {

    private static final Logger log = LoggerFactory.getLogger(HttpSiconfiIbgeClient.class);

    private static final Map<String, String> IBGE_CODIGO_PARA_UF = Map.ofEntries(
            Map.entry("11", "RO"), Map.entry("12", "AC"), Map.entry("13", "AM"), Map.entry("14", "RR"),
            Map.entry("15", "PA"), Map.entry("16", "AP"), Map.entry("17", "TO"), Map.entry("21", "MA"),
            Map.entry("22", "PI"), Map.entry("23", "CE"), Map.entry("24", "RN"), Map.entry("25", "PB"),
            Map.entry("26", "PE"), Map.entry("27", "AL"), Map.entry("28", "SE"), Map.entry("29", "BA"),
            Map.entry("31", "MG"), Map.entry("32", "ES"), Map.entry("33", "RJ"), Map.entry("35", "SP"),
            Map.entry("41", "PR"), Map.entry("42", "SC"), Map.entry("43", "RS"), Map.entry("50", "MS"),
            Map.entry("51", "MT"), Map.entry("52", "GO"), Map.entry("53", "DF")
    );

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String siconfiBaseUrl;
    private final String ibgeBaseUrl;

    public HttpSiconfiIbgeClient(
            ObjectMapper objectMapper,
            @Value("${integracao.siconfi.base-url:https://apidatalake.tesouro.gov.br/ords/siconfi/tt}") String siconfiBaseUrl,
            @Value("${integracao.ibge.base-url:https://servicodados.ibge.gov.br/api/v1/localidades}") String ibgeBaseUrl) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .defaultHeader("Accept", "application/json")
                .defaultHeader("User-Agent", "e-Patrimonio/1.0 (+SICONFI-IBGE-Importer)")
                .build();
        this.objectMapper = objectMapper;
        this.siconfiBaseUrl = stripTrailingSlash(siconfiBaseUrl);
        this.ibgeBaseUrl = stripTrailingSlash(ibgeBaseUrl);
    }

    @Override
    public List<EnteExterno> buscarEntesPorUf(String uf) {
        String filtroUf = (uf == null || uf.isBlank()) ? "MT" : uf.trim().toUpperCase(Locale.ROOT);
        boolean todos = "ALL".equals(filtroUf);

        Map<String, String> nomesIbgeEstados = buscarNomesEstadosIbge();

        String body = restClient.get()
                .uri(siconfiBaseUrl + "/entes")
                .retrieve()
                .body(String.class);

        if (body == null || body.isBlank()) {
            return List.of();
        }

        JsonNode root = objectMapper.readTree(body);
        JsonNode items = root.path("items");
        if (!items.isArray()) {
            return List.of();
        }

        List<EnteExterno> resultado = new ArrayList<>();
        Set<String> ibgesVistos = new HashSet<>();
        Set<String> cnpjsVistos = new HashSet<>();

        for (JsonNode item : items) {
            String codIbge = text(item, "cod_ibge");
            String enteRaw = text(item, "ente");
            String ufItem = text(item, "uf");
            String esferaRaw = text(item, "esfera");
            String cnpjRaw = text(item, "cnpj");

            if (codIbge == null || enteRaw == null || cnpjRaw == null) continue;

            Ente.Esfera esfera = mapEsfera(esferaRaw);
            if (esfera == null) continue;

            String ufNorm = resolverUf(ufItem, codIbge, esfera);
            if (ufNorm == null) continue;

            if (!todos && !filtroUf.equals(ufNorm)) continue;

            String cnpjFormatado = formatarCnpj(cnpjRaw);
            if (cnpjFormatado == null) continue;

            if (!ibgesVistos.add(codIbge) || !cnpjsVistos.add(cnpjFormatado)) continue;

            String nomeOficial = formatarNomeOficial(enteRaw, esfera, ufNorm, nomesIbgeEstados);
            resultado.add(new EnteExterno(nomeOficial, ufNorm, codIbge, esfera, cnpjFormatado));
        }

        resultado.sort(Comparator.comparing(EnteExterno::uf)
                .thenComparing(e -> e.esfera().ordinal())
                .thenComparing(EnteExterno::nome));
        return resultado;
    }

    private Map<String, String> buscarNomesEstadosIbge() {
        Map<String, String> mapa = new HashMap<>();
        try {
            String body = restClient.get()
                    .uri(ibgeBaseUrl + "/estados")
                    .retrieve()
                    .body(String.class);
            if (body != null && !body.isBlank()) {
                JsonNode arr = objectMapper.readTree(body);
                if (arr.isArray()) {
                    for (JsonNode st : arr) {
                        String sigla = text(st, "sigla");
                        String nome = text(st, "nome");
                        if (sigla != null && nome != null) {
                            mapa.put(sigla.toUpperCase(Locale.ROOT), nome);
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Falha ao consultar nomes oficiais de UF no IBGE (prosseguindo apenas com SICONFI): {}", e.getMessage());
        }
        return mapa;
    }

    static String resolverUf(String ufItem, String codIbge, Ente.Esfera esfera) {
        String u = ufItem == null ? "" : ufItem.trim().toUpperCase(Locale.ROOT);
        if (esfera == Ente.Esfera.ESTADUAL && (u.isEmpty() || "BR".equals(u))) {
            return IBGE_CODIGO_PARA_UF.get(codIbge);
        }
        if (u.length() == 2 && !"BR".equals(u)) {
            return u;
        }
        if (codIbge != null && codIbge.length() >= 2 && IBGE_CODIGO_PARA_UF.containsKey(codIbge.substring(0, 2))) {
            return IBGE_CODIGO_PARA_UF.get(codIbge.substring(0, 2));
        }
        return esfera == Ente.Esfera.FEDERAL ? "DF" : null;
    }

    static Ente.Esfera mapEsfera(String esferaRaw) {
        if (esferaRaw == null) return null;
        return switch (esferaRaw.trim().toUpperCase(Locale.ROOT)) {
            case "M", "MUNICIPAL" -> Ente.Esfera.MUNICIPAL;
            case "E", "D", "ESTADUAL" -> Ente.Esfera.ESTADUAL;
            case "U", "F", "FEDERAL" -> Ente.Esfera.FEDERAL;
            default -> null;
        };
    }

    static String formatarCnpj(String raw) {
        String digits = raw.replaceAll("\\D", "");
        if (digits.isEmpty() || digits.length() > 14) return null;
        String padded = String.format("%14s", digits).replace(' ', '0');
        return padded.substring(0, 2) + "." + padded.substring(2, 5) + "." + padded.substring(5, 8)
                + "/" + padded.substring(8, 12) + "-" + padded.substring(12, 14);
    }

    static String formatarNomeOficial(String enteRaw, Ente.Esfera esfera, String uf, Map<String, String> estadosIbge) {
        String clean = enteRaw.trim();
        if (esfera == Ente.Esfera.MUNICIPAL) {
            if (clean.toLowerCase(Locale.ROOT).startsWith("prefeitura")
                    || clean.toLowerCase(Locale.ROOT).startsWith("município")
                    || clean.toLowerCase(Locale.ROOT).startsWith("municipio")) {
                return trunc(clean, 150);
            }
            return trunc("Prefeitura Municipal de " + clean, 150);
        }
        if (esfera == Ente.Esfera.ESTADUAL) {
            if ("DF".equals(uf)) return "Governo do Distrito Federal";
            String nomeUf = estadosIbge.getOrDefault(uf, clean);
            if (nomeUf.toLowerCase(Locale.ROOT).startsWith("governo")
                    || nomeUf.toLowerCase(Locale.ROOT).startsWith("estado")) {
                return trunc(nomeUf, 150);
            }
            return trunc("Governo do Estado de " + nomeUf, 150);
        }
        return trunc(clean, 150);
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) return null;
        String s = v.asString();
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private static String trunc(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static String stripTrailingSlash(String url) {
        return url != null && url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
