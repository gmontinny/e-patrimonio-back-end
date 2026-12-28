package br.com.gmontinny.application.relatorio;

import java.util.Collection;
import java.util.Map;

public interface RelatorioRendererPort {
    byte[] render(String templateName, Map<String, Object> parameters, Collection<?> rows, FormatoRelatorio formato);
}
