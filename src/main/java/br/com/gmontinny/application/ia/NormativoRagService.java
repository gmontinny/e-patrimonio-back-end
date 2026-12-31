package br.com.gmontinny.application.ia;

import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.*;

/**
 * Base normativa curada (RAG leve em memória) com trechos oficiais de referência
 * para fundamentação jurídica e contábil do Agente Patrimonial:
 * Decreto Estadual MT nº 194/2015, NBC TSP 07, MCASP (STN), Manual APLIC (TCE-MT) e Lei nº 14.133/2021.
 */
@Service
public class NormativoRagService {

    private static final List<TrechoNormativo> BASE = List.of(
            new TrechoNormativo("DEC-MT-194-2015-ART1", "Decreto Estadual MT nº 194/2015",
                    "Art. 1º a 5º — Tombamento e Responsabilidade",
                    "Todo bem móvel permanente adquirido ou incorporado ao patrimônio público estadual deve ser imediatamente tombado com identificação patrimonial única e vinculado a Termo de Responsabilidade assinado pelo servidor guardião.",
                    Set.of("tombamento", "termo", "responsabilidade", "guardiao", "permanente", "incorporacao", "decreto", "194")),
            new TrechoNormativo("DEC-MT-194-2015-BAIXA", "Decreto Estadual MT nº 194/2015",
                    "Seção de Baixa e Inservibilidade",
                    "A baixa de bens inservíveis (ocioso, recuperável, antieconômico ou irrecuperável) exige processo administrativo formal, laudo de comissão de avaliação e, nos casos de extravio, furto ou sinistro, Boletim de Ocorrência e sindicância.",
                    Set.of("baixa", "inservivel", "antieconomico", "irrecuperavel", "ocioso", "recuperavel", "laudo", "sindicancia", "extravio", "furto", "sinistro", "boletim", "parecer")),
            new TrechoNormativo("DEC-MT-194-2015-INV", "Decreto Estadual MT nº 194/2015",
                    "Seção de Inventário Anual",
                    "O inventário físico anual de bens permanentes é obrigatório por Unidade Gestora, conduzido por comissão designada por portaria, devendo conciliar os bens localizados, divergentes e não localizados com a contabilidade.",
                    Set.of("inventario", "anual", "portaria", "comissao", "ata", "nao", "localizado", "divergencia", "conciliacao")),
            new TrechoNormativo("NBC-TSP-07-DEPR", "NBC TSP 07 (Ativo Imobilizado)",
                    "Itens 59 a 78 — Depreciação e Vida Útil",
                    "A depreciação inicia-se quando o ativo está disponível para uso, pelo método linear sobre o valor depreciável (valor de aquisição menos valor residual). Terrenos, obras de arte e bens de uso comum possuem vida útil indefinida e não são depreciáveis.",
                    Set.of("depreciacao", "vida", "util", "residual", "linear", "terreno", "imovel", "nbc", "tsp", "07", "nao", "depreciavel")),
            new TrechoNormativo("NBC-TSP-07-REAV", "NBC TSP 07 (Ativo Imobilizado)",
                    "Itens 44 a 58 e 79 — Reavaliação e Impairment",
                    "Após o reconhecimento inicial, bens podem ser reavaliados a valor justo mediante laudo técnico ou ajustados por redução ao valor recuperável (impairment). O recálculo da depreciação após ajuste de valor contábil é estritamente prospectivo.",
                    Set.of("reavaliacao", "impairment", "recuperavel", "laudo", "valor", "justo", "prospectivo", "ajuste", "contabil")),
            new TrechoNormativo("MCASP-PCASP-12311", "MCASP 10ª Ed. / PCASP",
                    "Grupo 1.2.3.1.1 — Bens Móveis",
                    "Contas patrimoniais PCASP para bens móveis: 1.2.3.1.1.01.01 (Máquinas, Aparelhos, Equipamentos e Ferramentas), 1.2.3.1.1.02.01 (Equipamentos de Processamento de Dados / TIC), 1.2.3.1.1.03.01 (Mobiliário em Geral), 1.2.3.1.1.04.02 (Veículos Diversos), 1.2.3.1.1.05.01 (Aparelhos de Medição e Orientação).",
                    Set.of("pcasp", "mcasp", "conta", "classificacao", "moveis", "informatica", "notebook", "computador", "servidor", "mobiliario", "mesa", "cadeira", "veiculo", "carro", "caminhonete", "ar", "condicionado", "maquina", "equipamento")),
            new TrechoNormativo("MCASP-PCASP-12321", "MCASP 10ª Ed. / PCASP",
                    "Grupo 1.2.3.2.1 — Bens Imóveis",
                    "Contas patrimoniais PCASP para bens imóveis: 1.2.3.2.1.01.01 (Bens de Uso Especial — Edifícios, Escolas, Hospitais, Sedes), 1.2.3.2.1.01.02 (Terrenos e Glebas — não depreciável), 1.2.3.2.1.02.01 (Bens Dominicais). Exigem matrícula cartorial, CAR/SIGEF quando rural e georreferenciamento.",
                    Set.of("imovel", "imoveis", "terreno", "edificio", "predio", "escola", "hospital", "matricula", "cartorio", "car", "sigef", "poligono", "pcasp", "1.2.3.2.1")),
            new TrechoNormativo("TCE-MT-APLIC", "Manual APLIC — TCE-MT",
                    "Carga Patrimonial Mensal e Anual",
                    "A remessa APLIC/TCE-MT exige integridade de conta PCASP, tipo de incorporação, código De-Para da modalidade de baixa, vinculação à Unidade Gestora e lastro probatório documental (Nota Fiscal em compras, Laudo de Baixa e Boletim de Ocorrência em extravios).",
                    Set.of("tce", "aplic", "remessa", "xml", "validacao", "critica", "nota", "fiscal", "de-para", "prestacao", "contas")),
            new TrechoNormativo("CGE-MT-CONTROLE", "Diretrizes CGE-MT / Controle Interno",
                    "Trilhas de Auditoria e Detecção de Anomalias",
                    "Constituem indícios prioritários de auditoria patrimonial: transferências em ciclo (vai-e-volta), baixas precoces com alto valor residual, outliers de preço de aquisição acima da média de mercado, concentração excessiva de fornecedores, divergência geoespacial e bens recorrentemente não localizados em inventário.",
                    Set.of("cge", "auditoria", "anomalia", "fraude", "ciclo", "transferencia", "outlier", "fornecedor", "alerta", "radar", "nota", "tecnica")),
            new TrechoNormativo("LEI-14133-ALIENACAO", "Lei Federal nº 14.133/2021",
                    "Art. 76 — Alienação e Desfazimento de Bens Públicos",
                    "A alienação de bens móveis públicos subordina-se à existência de interesse público devidamente justificado, avaliação prévia e licitação na modalidade leilão, dispensada nos casos legais de doação para fins de interesse social ou permuta entre órgãos.",
                    Set.of("14133", "alienacao", "leilao", "doacao", "desfazimento", "licitacao", "avaliacao"))
    );

    public List<TrechoNormativo> buscarRelevantes(String consulta, int limite) {
        Set<String> tokens = tokenizar(consulta);
        if (tokens.isEmpty()) {
            return BASE.stream().limit(Math.max(1, limite)).toList();
        }
        return BASE.stream()
                .map(t -> Map.entry(t, calcularScore(t, tokens)))
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<TrechoNormativo, Integer>comparingByValue().reversed())
                .limit(Math.max(1, limite))
                .map(Map.Entry::getKey)
                .toList();
    }

    private static int calcularScore(TrechoNormativo trecho, Set<String> tokens) {
        int score = 0;
        String textoNorm = normalizar(trecho.norma() + " " + trecho.artigo() + " " + trecho.trecho());
        for (String tk : tokens) {
            if (trecho.palavrasChave().contains(tk)) score += 3;
            else if (textoNorm.contains(tk)) score += 1;
        }
        return score;
    }

    private static Set<String> tokenizar(String texto) {
        if (texto == null || texto.isBlank()) return Set.of();
        String norm = normalizar(texto);
        Set<String> res = new HashSet<>();
        for (String p : norm.split("[^a-z0-9.]+")) {
            if (p.length() >= 2) res.add(p);
        }
        return res;
    }

    private static String normalizar(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    public record TrechoNormativo(
            String codigo,
            String norma,
            String artigo,
            String trecho,
            Set<String> palavrasChave
    ) {}
}
