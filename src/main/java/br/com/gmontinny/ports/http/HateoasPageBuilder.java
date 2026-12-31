package br.com.gmontinny.ports.http;

import org.springframework.hateoas.IanaLinkRelations;
import org.springframework.hateoas.Link;
import org.springframework.hateoas.PagedModel;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.*;
import java.util.function.Function;

/**
 * Construtor utilitário de {@link PagedModel} HATEOAS (HAL) com links
 * {@code self}, {@code first}, {@code prev}, {@code next}, {@code last}
 * e limites seguros ({@code size} padrão 20, máximo 200).
 */
public final class HateoasPageBuilder {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 200;

    private HateoasPageBuilder() {}

    public static int sanitizePage(Integer page) {
        return (page == null || page < 0) ? 0 : page;
    }

    public static int sanitizeSize(Integer size) {
        if (size == null || size <= 0) return DEFAULT_SIZE;
        return Math.min(size, MAX_SIZE);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static <T> List<T> sort(List<T> items, String sortParam, Map<String, Function<T, Comparable>> extractors) {
        if (sortParam == null || sortParam.isBlank() || items.size() <= 1 || extractors.isEmpty()) {
            return items;
        }
        String[] parts = sortParam.trim().split(",");
        String field = parts[0].trim();
        boolean desc = parts.length > 1 && "desc".equalsIgnoreCase(parts[1].trim());
        Function<T, Comparable> fn = extractors.get(field);
        if (fn == null) {
            return items;
        }
        Comparator<T> cmp = Comparator.comparing(fn, Comparator.nullsLast(Comparator.naturalOrder()));
        if (desc) cmp = cmp.reversed();
        return items.stream().sorted(cmp).toList();
    }

    public static <T> PagedModel<T> toPagedModel(List<T> allItems, Integer rawPage, Integer rawSize,
                                                 String sortParam, Map<String, ?> extraParams) {
        int page = sanitizePage(rawPage);
        int size = sanitizeSize(rawSize);
        long totalElements = allItems.size();
        int fromIndex = Math.min(page * size, allItems.size());
        int toIndex = Math.min(fromIndex + size, allItems.size());
        List<T> slice = allItems.subList(fromIndex, toIndex);
        return toPagedModelSlice(slice, totalElements, page, size, sortParam, extraParams);
    }

    /**
     * Monta {@link PagedModel} HATEOAS para consultas já paginadas no banco de dados (COUNT + LIMIT/OFFSET).
     */
    public static <T> PagedModel<T> toPagedModelSlice(List<T> pageItems, long totalElements,
                                                      Integer rawPage, Integer rawSize,
                                                      String sortParam, Map<String, ?> extraParams) {
        int page = sanitizePage(rawPage);
        int size = sanitizeSize(rawSize);
        long totalPages = totalElements == 0 ? 0 : (long) Math.ceil((double) totalElements / size);

        var metadata = new PagedModel.PageMetadata(size, page, totalElements, totalPages);
        List<Link> links = new ArrayList<>();
        links.add(buildPageLink(page, size, sortParam, extraParams, IanaLinkRelations.SELF.value()));
        links.add(buildPageLink(0, size, sortParam, extraParams, IanaLinkRelations.FIRST.value()));
        if (page > 0) {
            links.add(buildPageLink(page - 1, size, sortParam, extraParams, IanaLinkRelations.PREV.value()));
        }
        if (totalPages > 0 && page + 1 < totalPages) {
            links.add(buildPageLink(page + 1, size, sortParam, extraParams, IanaLinkRelations.NEXT.value()));
        }
        long lastPage = totalPages > 0 ? totalPages - 1 : 0;
        links.add(buildPageLink((int) lastPage, size, sortParam, extraParams, IanaLinkRelations.LAST.value()));

        return PagedModel.of(pageItems, metadata, links);
    }

    private static Link buildPageLink(int page, int size, String sortParam,
                                      Map<String, ?> extraParams, String rel) {
        var builder = ServletUriComponentsBuilder.fromCurrentRequestUri();
        if (extraParams != null) {
            extraParams.forEach((k, v) -> {
                if (v != null && !v.toString().isBlank()) {
                    builder.replaceQueryParam(k, v);
                }
            });
        }
        builder.replaceQueryParam("page", page);
        builder.replaceQueryParam("size", size);
        if (sortParam != null && !sortParam.isBlank()) {
            builder.replaceQueryParam("sort", sortParam);
        }
        return Link.of(builder.build().toUriString(), rel);
    }
}
