package com.dat.dateca.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

public record Pagina<T>(List<T> content, long totalElements, int number, int size) {
    public Pagina(Page<T> page) {
        this(page.getContent(), page.getTotalElements(), page.getNumber(), page.getSize());
    }

    public static PageRequest pedido(int page, int size, String sort, String... permitidos) {
        String[] partes = sort.split(",", -1);
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE
                || !List.of(permitidos).contains(partes[0]) || partes.length > 2
                || (partes.length == 2 && !List.of("asc", "desc").contains(partes[1]))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paginação ou ordenação inválida");
        }
        var direcao = partes.length == 2 && partes[1].equals("desc") ? Sort.Direction.DESC : Sort.Direction.ASC;
        return PageRequest.of(page, size, Sort.by(direcao, partes[0]).and(Sort.by("id")));
    }
}
