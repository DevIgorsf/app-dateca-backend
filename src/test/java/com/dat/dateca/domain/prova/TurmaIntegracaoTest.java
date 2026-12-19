package com.dat.dateca.domain.prova;

import com.dat.dateca.domain.course.*;
import com.dat.dateca.domain.question.*;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.turma.*;
import com.dat.dateca.domain.user.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Transactional
class TurmaIntegracaoTest {
    @Autowired TurmaService turmas;
    @Autowired Convocacoes avisos;
    @Autowired ProvaService provas;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate db;
    @Autowired Clock clock;
    @Autowired ProvaQuestaoRepository questoes;

    private User docente() {
        var u = new User(null,UUID.randomUUID().toString(),"teste",RoleEnum.PROFESSOR);
        em.persist(u);
        return u;
    }

    private record Perfil(User conta,Student aluno) {}
    private Perfil aluno(int n) {
        long login = 870000000L + n;
        var u = new User(null,String.valueOf(login),"teste",RoleEnum.STUDENT);
        em.persist(u);
        var s = new Student(null,login,"Aluno "+n,null,null,1,0);
        s.vincular(u);
        em.persist(s);
        em.flush();
        return new Perfil(u,s);
    }

    private TurmaService.Publicacao pedido(List<UUID> ids) {
        var curso = new Course(new CourseForm(null,UUID.randomUUID().toString(),"Redes",1,List.of()));
        em.persist(curso);
        var q = new QuestionMultipleChoice("Pergunta",PointsEnum.EASY,curso,null,'A',"Sim","Não",null,null,null);
        em.persist(q);
        em.flush();
        var item = new MontagemProvaService.Item(QuestaoBancoDTO.Origem.AVULSA,q.getId().toString());
        return new TurmaService.Publicacao(new MontagemProvaService.Pedido("Avaliação","Redes",PointsEnum.EASY,
                null,null,LocalDate.now(clock),false,false,List.of(item)),ids);
    }

    private UUID convite(User u,UUID id) {
        turmas.convite(u,id,LocalDate.now(clock).plusDays(1));
        return UUID.fromString(turmas.detalhe(u,id).turma().convite());
    }

    @Test
    void isolaTurmasERegistraInclusaoPosteriorSemAlterarMatriculasAnteriores() {
        var dono = docente();
        var outro = docente();
        var id = turmas.criar(dono,new TurmaService.Cadastro("A","Redes","2026")).id();
        var codigo = convite(dono,id);
        var a = aluno(1);
        var b = aluno(2);
        var fora = aluno(3);
        turmas.entrar(a.conta(),codigo);
        turmas.entrar(a.conta(),codigo);
        assertThat(turmas.detalhe(dono,id).historico()).hasSize(1);
        var prova = turmas.publicar(dono,id,pedido(List.of(a.aluno().getId()))).id();
        turmas.entrar(b.conta(),codigo);
        assertThat(turmas.painel(b.conta()).provas()).isEmpty();
        assertThat(provas.listarPublicas(b.aluno())).extracting(ProvaResumoDTO::id).doesNotContain(prova);
        assertThatThrownBy(() -> provas.buscarParaAluno(prova,b.aluno())).isInstanceOf(ProvaAccessDeniedException.class);
        assertThatThrownBy(() -> turmas.detalhe(outro,id)).isInstanceOf(ProvaAccessDeniedException.class);
        assertThatThrownBy(() -> turmas.publicar(dono,id,pedido(List.of(a.aluno().getId()))))
                .isInstanceOf(ProvaConflitoException.class);
        turmas.ajustar(dono,id,prova,b.aluno().getId(),false);
        assertThat(turmas.painel(b.conta()).provas()).hasSize(1);
        turmas.sair(a.conta(),id);
        assertThat(turmas.painel(a.conta()).provas()).hasSize(1);
        turmas.convite(dono,id,null);
        assertThatThrownBy(() -> turmas.entrar(fora.conta(),codigo)).isInstanceOf(ProvaInvalidaException.class);
        assertThatThrownBy(() -> provas.ranking(prova,fora.aluno())).isInstanceOf(ProvaAccessDeniedException.class);
        avisos.lembrar();
        avisos.lembrar();
        assertThat(db.queryForObject("select count(*) from notificacao where chave_dedup=?",Integer.class,"PRAZO:"+prova)).isEqualTo(2);
        assertThat(db.queryForObject("select count(*) from notificacao where chave_dedup=?",Integer.class,"ABERTA:"+prova)).isEqualTo(2);
        turmas.ajustar(dono,id,prova,a.aluno().getId(),true);
        turmas.ajustar(dono,id,prova,b.aluno().getId(),true);
        assertThat(turmas.detalhe(dono,id).aplicacoes().getFirst().adesao()).isNull();
        assertThatThrownBy(() -> provas.iniciar(prova,a.aluno())).isInstanceOf(ProvaAccessDeniedException.class);
    }

    @Test
    void calculaAdesaoPorEntregaMesmoEmBrancoEContaAusenciasSoNoFim() {
        var dono = docente();
        var id = turmas.criar(dono,new TurmaService.Cadastro("B","Redes","2026")).id();
        var codigo = convite(dono,id);
        List<Perfil> alunos = new ArrayList<>();
        for (int i=0;i<30;i++) {
            var a = aluno(i);
            alunos.add(a);
            turmas.entrar(a.conta(),codigo);
        }
        var solicitacao = pedido(alunos.stream().map(a->a.aluno().getId()).toList());
        var prova = turmas.publicar(dono,id,solicitacao).id();
        var primeiro = alunos.getFirst().aluno();
        provas.buscarParaAluno(prova,primeiro);
        em.flush();
        assertThat(turmas.detalhe(dono,id).aplicacoes().getFirst().participantes())
                .extracting(TurmaService.Participante::situacao).contains("INICIADO");
        provas.responder(prova,new ProvaResponderForm(List.of()),primeiro);
        em.flush();
        for (int i=1;i<25;i++) db.update("""
                insert into prova_submissao(id,acertos,pontuacao,respondido_em,student_id,prova_id)
                values(uuid_to_bin(uuid()),0,0,now(),uuid_to_bin(?),uuid_to_bin(?))
                """,alunos.get(i).aluno().getId().toString(),prova.toString());
        for (int i=28;i<30;i++) turmas.ajustar(dono,id,prova,alunos.get(i).aluno().getId(),true);
        assertThat(turmas.detalhe(dono,id).aplicacoes().getFirst().ausentes()).isZero();
        db.update("update prova set data_encerramento=? where id=uuid_to_bin(?)",LocalDate.now(clock).minusDays(1),prova.toString());
        em.clear();
        var resumo = turmas.detalhe(dono,id).aplicacoes().getFirst();
        assertThat(resumo.ausentes()).isEqualTo(3);
        assertThat(resumo.elegiveis()).isEqualTo(28);
        assertThat(resumo.entregas()).isEqualTo(25);
        assertThat(resumo.adesao()).isEqualTo(89.3);
        assertThat(questoes.poolParaSimulado(primeiro.getId(),List.of(),LocalDate.now(clock)))
                .noneMatch(q -> q.getProva().getId().equals(prova));
    }
}
