package com.dat.dateca.questoes.infrastructure;

import com.dat.dateca.domain.question.BancoEditorialService;
import com.dat.dateca.questoes.contracts.ComentariosEditoriais;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
class ComentariosDoBancoEditorial implements ComentariosEditoriais {
    private final BancoEditorialService editorial;

    @Override
    public Map<String, String> comentarios(List<String> questoes) {
        return editorial.comentarios(questoes);
    }
}
