package com.dat.dateca;

import com.dat.dateca.domain.prova.*;
import com.dat.dateca.domain.question.PointsEnum;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class ProvaQuestoesAdminTest {
    @Autowired ProvaRepository repository;
    @Autowired ProvaService service;

    @Test
    void listaQuestoesDeProvasPublicadasERascunhosSemUnificarEnunciadosIguais() {
        var publicada = salvar("Publicada", true, "Mesmo texto", "Outra questão");
        var rascunho = salvar("Rascunho", false, "Mesmo texto");

        var questoes = service.listarQuestoesAdmin();
        assertThat(questoes).filteredOn(q -> q.provaId().equals(publicada.getId()))
                .extracting(ProvaQuestaoResumoDTO::statement)
                .containsExactly("Mesmo texto", "Outra questão");
        assertThat(questoes).contains(new ProvaQuestaoResumoDTO(
                rascunho.getQuestoes().getFirst().getId(), rascunho.getId(), "Rascunho",
                0, "Mesmo texto", PointsEnum.EASY));
    }

    private Prova salvar(String titulo, boolean publicada, String... textos) {
        var questoes = List.of(textos).stream()
                .map(t -> new ProvaQuestaoForm(t, "a", "b", "c", "d", "e", 'A', null))
                .toList();
        var form = new ProvaForm(titulo, null, "Disciplina", PointsEnum.EASY, null,
                questoes, null, null, null, null, VisibilidadeProva.TODOS, null);
        return repository.saveAndFlush(new Prova(form, UUID.randomUUID(), publicada));
    }
}
