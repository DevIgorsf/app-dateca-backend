package com.dat.dateca;

import com.dat.dateca.domain.prova.*;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.RoleEnum;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.dat.dateca.questoes.contracts.PointsEnum;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class ProvaRelatorioAcessoTest {
    @Autowired ProvaRepository repository;
    @Autowired ProvaService service;

    @Test
    void professorSoConsultaRelatorioDaProvaQueImportou() {
        var prova = salvar("Publicada", true, "Questão");
        var professor = new User(42L, "prof", "senha", RoleEnum.PROFESSOR);
        assertThatThrownBy(() -> service.relatorio(prova.getId(), Contas.de(professor)))
                .isInstanceOf(ProvaAccessDeniedException.class);
        prova.registrarImportador(42L);
        repository.saveAndFlush(prova);
        assertThat(service.relatorio(prova.getId(), Contas.de(professor))).isNotNull();
        var outro = new User(43L, "outro", "senha", RoleEnum.PROFESSOR);
        assertThatThrownBy(() -> service.relatorio(prova.getId(), Contas.de(outro)))
                .isInstanceOf(ProvaAccessDeniedException.class);
        assertThat(service.relatorio(prova.getId(), Contas.de(new User(44L, "admin", "senha", RoleEnum.ADMIN)))).isNotNull();
    }

    @Test
    void impressaoRespeitaAutoriaESegueOrdemOriginalSemIniciarTentativa() {
        var prova = salvar("Avaliação", true, "Primeira", "Segunda");
        prova.registrarImportador(42L);
        repository.saveAndFlush(prova);
        var professor = new User(42L, "prof", "senha", RoleEnum.PROFESSOR);
        var outro = new User(43L, "outro", "senha", RoleEnum.PROFESSOR);
        assertThatThrownBy(() -> service.impressao(prova.getId(), Contas.de(outro)))
                .isInstanceOf(ProvaAccessDeniedException.class);
        var impressao = service.impressao(prova.getId(), Contas.de(professor));
        assertThat(impressao.tentativa()).isNull();
        assertThat(impressao.questoes()).extracting(ProvaQuestaoAlunoDTO::statement)
                .containsExactly("Primeira", "Segunda");
        assertThat(service.impressao(prova.getId(), Contas.de(new User(44L, "admin", "senha", RoleEnum.ADMIN))))
                .isEqualTo(impressao);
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
