package br.com.gmontinny.infrastructure.integracao;

import br.com.gmontinny.application.integracao.ExportadorTcePort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class TceExporterRegistry {

    private final Map<String, ExportadorTcePort> adaptadores;

    public TceExporterRegistry(List<ExportadorTcePort> adaptadores) {
        this.adaptadores = adaptadores.stream()
                .collect(Collectors.toMap(
                        a -> chave(a.tceCodigo(), a.layoutVersao()),
                        Function.identity()
                ));
    }

    public ExportadorTcePort resolve(String tceCodigo, String layoutVersao) {
        return Optional.ofNullable(adaptadores.get(chave(tceCodigo, layoutVersao)))
                .orElseThrow(() -> new IllegalArgumentException(
                        "adaptador não encontrado para tceCodigo=%s layoutVersao=%s"
                                .formatted(tceCodigo, layoutVersao)));
    }

    public List<LayoutDisponivel> listarLayouts() {
        return adaptadores.values().stream()
                .map(a -> new LayoutDisponivel(a.tceCodigo(), a.layoutVersao()))
                .toList();
    }

    private static String chave(String tceCodigo, String layoutVersao) {
        return tceCodigo + "::" + layoutVersao;
    }

    public record LayoutDisponivel(String tceCodigo, String layoutVersao) {}
}
