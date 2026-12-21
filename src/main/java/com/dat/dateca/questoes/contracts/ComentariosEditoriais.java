package com.dat.dateca.questoes.contracts;

import java.util.List;
import java.util.Map;

public interface ComentariosEditoriais {
    /** Resolução e referência do banco editorial por identificador de questão. Omite questões sem texto. */
    Map<String, String> comentarios(List<String> questoes);
}
