package com.dat.dateca.domain.prova;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.avaliacoes.application.RevisaoAplicacao;
import com.dat.dateca.questoes.contracts.OrigemQuestao;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.domain.course.*;
import com.dat.dateca.domain.professor.Professor;
import com.dat.dateca.domain.professor.ProfessorCreate;
import com.dat.dateca.domain.question.*;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.Contas;
import com.dat.dateca.academico.application.GestaoDeTurmas;
import com.dat.dateca.avaliacoes.application.AplicacaoTurma;
import com.dat.dateca.avaliacoes.application.Convocacoes;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;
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
    @Autowired GestaoDeTurmas turmas;
    @Autowired AplicacaoTurma aplicacoes;
    @Autowired Convocacoes avisos;
    @Autowired ProvaService provas;
    @Autowired com.dat.dateca.avaliacoes.application.TentativasProva tentativas;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate db;
    @Autowired Clock clock;
    @Autowired com.dat.dateca.domain.simulado.BancoDeTreino treino;

    @Autowired BancoEditorialService editorial;
    @Autowired RevisaoAplicacao revisoes;
    @Autowired CorrecoesPublicadas banco;
    @Autowired com.dat.dateca.avaliacoes.application.AvisosDeProva avisosDeProva;

    @Test
    void simulaAnulacaoERecalculaUmaVezSemReenviarTentativas() {
        var dono=docente();
        var turma=turmas.criar(dono,new GestaoDeTurmas.Cadastro("A","Redes","2027")).id();
        var codigo=convite(dono,turma);
        List<Perfil> lista=new ArrayList<>();
        for (int i=0;i<20;i++) {
            var perfil=aluno(i);
            lista.add(perfil);
            turmas.entrar(perfil.conta(),codigo);
        }
        var id=aplicacoes.publicar(dono,turma,pedido(dono,lista.stream().map(x->x.aluno().getId()).toList())).id();
        var primeiro=lista.getFirst();
        var q=em.find(Prova.class,id).getQuestoes().getFirst();
        for (int i=0;i<20;i++) {
            var respostas=i<5?List.of(new ProvaRespostaForm(q.getId(),'A')):List.<ProvaRespostaForm>of();
            tentativas.responder(id,new ProvaResponderForm(respostas),lista.get(i).aluno().getId());
        }
        em.flush();
        assertThat(avisosDeProva.avisarRespostasNaAplicacao(id)).as("um aviso ao professor por prova e dia").isEqualTo(1);
        assertThat(avisosDeProva.avisarRespostasNaAplicacao(id)).isZero();
        assertThat(db.queryForList("select tipo from notificacao where conta_id=?",String.class,dono.contaId()))
                .filteredOn("RESPOSTAS_NA_APLICACAO"::equals).hasSize(1);
        assertThat(db.queryForObject("select count(*) from notificacao where conta_id=? and tipo='ALUNO_ENTROU_NA_TURMA'",
                Integer.class,dono.contaId())).isEqualTo(20);
        editorial.relatar(primeiro.conta(),q.getId().toString(),new BancoEditorialService.Relato("Gabarito","Rever questão"));
        var relato=editorial.fila(dono,"ABERTA").getFirst().id();
        var proposta=new RevisaoAplicacao.Proposta(RevisaoAplicacao.Tipo.ANULAR,null,null,"Interno","Ponto para todos");
        var impacto=revisoes.simular(dono,relato,proposta);
        assertThat(impacto.entregas()).isEqualTo(20);
        assertThat(impacto.aumentos()).isEqualTo(15);
        assertThat(tentativas.resultado(id,lista.getLast().aluno().getId()).pontuacao()).isZero();
        revisoes.publicar(dono,relato,impacto);
        revisoes.publicar(dono,relato,impacto);
        em.flush();
        em.clear();
        var resultado=tentativas.resultado(id,lista.getLast().aluno().getId());
        assertThat(resultado.pontuacao()).isEqualTo(5);
        assertThat(resultado.gabarito().getFirst().respostaEscolhida()).isNull();
        assertThat(resultado.gabarito().getFirst().correta()).isTrue();
        assertThat(revisoes.minhas(lista.getLast().conta())).singleElement().satisfies(h -> {
            assertThat(h.antes()).isZero();
            assertThat(h.depois()).isEqualTo(5);
            assertThat(h.comunicado()).isEqualTo("Ponto para todos");
        });
        assertThat(editorial.fila(dono,"RESOLVIDA").getFirst().aumentos()).isEqualTo(15);
        assertThat(db.queryForObject("select count(*) from desempenho_questao where prova_id=uuid_to_bin(?) and acertou",Integer.class,id.toString())).isEqualTo(20);
        assertThat(db.queryForObject("select count(*) from caderno_item where prova_questao_id=uuid_to_bin(?)",Integer.class,q.getId().toString())).isZero();
        assertThat(db.queryForObject("select count(*) from notificacao where tipo='REVISAO_PUBLICADA'",Integer.class)).isEqualTo(20);
    }

    @Test
    void separaCopiasFuturasDaNotaEProtegeGabaritoAteEncerrar() {
        var dono=docente();
        var outro=docente();
        var turma=turmas.criar(dono,new GestaoDeTurmas.Cadastro("B","Redes","2027")).id();
        var codigo=convite(dono,turma);
        var a=aluno(110);
        var b=aluno(111);
        turmas.entrar(a.conta(),codigo);
        turmas.entrar(b.conta(),codigo);
        var base=pedido(dono,List.of(a.aluno().getId(),b.aluno().getId()));
        var form=new MontagemProvaService.Pedido("Avaliação","Redes",PointsEnum.EASY,null,null,
                LocalDate.now(clock),true,false,base.prova().questoes());
        var id=aplicacoes.publicar(dono,turma,new AplicacaoTurma.Publicacao(form,base.destinatarios())).id();
        var q=em.find(Prova.class,id).getQuestoes().getFirst();
        tentativas.responder(id,new ProvaResponderForm(List.of(new ProvaRespostaForm(q.getId(),'A'))),a.aluno().getId());
        em.flush();
        var relato=new BancoEditorialService.Relato("Gabarito","Revisar");
        editorial.relatar(a.conta(),q.getId().toString(),relato);
        long numero=editorial.fila(dono,"ABERTA").getFirst().id();
        var futura=new RevisaoAplicacao.Proposta(RevisaoAplicacao.Tipo.FUTURA,'B',null,"Interno","Outra edição");
        assertThatThrownBy(()->revisoes.simular(outro,numero,futura)).isInstanceOf(ProvaAccessDeniedException.class);
        var previa=revisoes.simular(dono,numero,futura);
        revisoes.publicar(dono,numero,previa);
        assertThat(q.getCorrectAnswer()).isEqualTo('A');
        assertThat(banco.paraCopia(q).correta()).isEqualTo('B');
        editorial.relatar(a.conta(),q.getId().toString(),relato);
        var correcao=new RevisaoAplicacao.Proposta(RevisaoAplicacao.Tipo.GABARITO,'B',null,"Interno","Revista");
        var antiga=revisoes.simular(dono,numero,correcao);
        tentativas.responder(id,new ProvaResponderForm(List.of(new ProvaRespostaForm(q.getId(),'B'))),b.aluno().getId());
        em.flush();
        assertThatThrownBy(()->revisoes.publicar(dono,numero,antiga)).isInstanceOf(ProvaConflitoException.class);
        var nova=revisoes.simular(dono,numero,correcao);
        assertThat(nova.aumentos()).isOne();
        assertThat(nova.reducoes()).isOne();
        revisoes.publicar(dono,numero,nova);
        em.flush();
        assertThat(revisoes.historico(dono)).hasSize(2);
        assertThat(revisoes.historico(outro)).isEmpty();
        assertThat(revisoes.minhas(a.conta())).hasSize(2).allMatch(h->h.tipo()==null && h.depois()==null);
        assertThat(tentativas.resultado(id,a.aluno().getId()).gabaritoDisponivel()).isFalse();
        db.update("update prova set data_encerramento=? where id=uuid_to_bin(?)",LocalDate.now(clock).minusDays(1),id.toString());
        em.clear();
        assertThat(revisoes.minhas(b.conta()).getFirst().depois()).isEqualTo(5);
        assertThat(tentativas.resultado(id,a.aluno().getId()).pontuacao()).isZero();
        assertThat(provas.ranking(id,b.aluno().getId()).getFirst().acertos()).isOne();
    }

    @Autowired com.dat.dateca.domain.desempenho.DesempenhoConsultaService desempenho;

    @Test
    void isolaExportacoesERetomaEntregaPrivadaComImagemClassificacaoERevisao() {
        var autor = docente();
        var outro = docente();
        var turma = turmas.criar(autor, new GestaoDeTurmas.Cadastro("A", "Redes", "2027")).id();
        var segunda = turmas.criar(outro, new GestaoDeTurmas.Cadastro("B", "Redes", "2027")).id();
        var aluno = aluno(301);
        var fora = aluno(302);
        turmas.entrar(aluno.conta(), convite(autor, turma));
        turmas.entrar(fora.conta(), convite(outro, segunda));
        var base = pedido(autor,List.of(aluno.aluno().getId()));
        var form = new MontagemProvaService.Pedido("Privada", "Redes", PointsEnum.EASY, 30,
                LocalDate.now(clock), LocalDate.now(clock), true, false, base.prova().questoes());
        var id = aplicacoes.publicar(autor, turma, new AplicacaoTurma.Publicacao(form, base.destinatarios())).id();
        var q = em.find(Prova.class, id).getQuestoes().getFirst();
        q.getImagens().add(new byte[]{1,2,3});
        em.flush();
        editorial.salvar(autor, List.of(q.getId().toString()),
                new BancoEditorialService.Ficha("Redes", "", "Protocolos", null, null), false);
        assertThatThrownBy(() -> provas.impressao(id, outro)).isInstanceOf(ProvaAccessDeniedException.class);
        assertThatThrownBy(() -> provas.relatorio(id, outro)).isInstanceOf(ProvaAccessDeniedException.class);
        assertThatThrownBy(() -> desempenho.evolucaoDaTurma(outro, 4, id, null, true))
                .isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> tentativas.iniciar(id, fora.aluno().getId())).isInstanceOf(ProvaAccessDeniedException.class);
        assertThat(provas.impressao(id, autor).questoes().getFirst().imagens()).hasSize(1);
        var inicio = tentativas.iniciar(id, aluno.aluno().getId());
        var respostas = List.of(new ProvaRespostaForm(q.getId(), 'B'));
        tentativas.salvarRascunho(id, new ProvaRascunhoForm(respostas), aluno.aluno().getId());
        em.flush();
        em.clear();
        var retomada = tentativas.abrir(id, aluno.aluno().getId());
        assertThat(retomada.tentativa().prazo().getEpochSecond()).isEqualTo(inicio.tentativa().prazo().getEpochSecond());
        assertThat(retomada.tentativa().respostas()).isEqualTo(respostas);
        assertThat(retomada.questoes().getFirst().imagens()).containsExactly("data:image/jpeg;base64,AQID");
        assertThat(tentativas.responder(id, new ProvaResponderForm(respostas), aluno.aluno().getId()).gabaritoDisponivel()).isFalse();
        em.flush();
        assertThat(desempenho.evolucaoDoAluno(aluno.aluno().getId(), 4, true).topicos()).isEmpty();
        assertThat(provas.relatorio(id, autor).participantes()).isOne();
        db.update("update prova set data_encerramento=? where id=uuid_to_bin(?)", LocalDate.now(clock).minusDays(1), id.toString());
        em.clear();
        editorial.relatar(aluno.conta(), q.getId().toString(), new BancoEditorialService.Relato("Gabarito","Conferir"));
        var relato = editorial.fila(autor, "ABERTA").getFirst().id();
        var decisao = new RevisaoAplicacao.Proposta(RevisaoAplicacao.Tipo.GABARITO, 'B', null, "Análise", "Corrigido");
        revisoes.publicar(autor, relato, revisoes.simular(autor, relato, decisao));
        em.flush();
        em.clear();
        assertThat(tentativas.resultado(id, aluno.aluno().getId()).acertos()).isOne();
        assertThat(desempenho.evolucaoDoAluno(aluno.aluno().getId(), 4).topicos().getFirst().topico()).isEqualTo("Protocolos");
        assertThat(desempenho.evolucaoDaTurma(autor, 4, id, null, true).totais().acertos()).isOne();
        assertThat(revisoes.minhas(fora.conta())).isEmpty();
    }

    private ContaAutenticada docente() {
        var u = new User(null,UUID.randomUUID().toString(),"teste",RoleEnum.PROFESSOR);
        em.persist(u);
        return Contas.de(u);
    }

    private record Perfil(ContaAutenticada conta,Student aluno) {}
    private Perfil aluno(int n) {
        long login = 870000000L + n;
        var u = new User(null,String.valueOf(login),"teste",RoleEnum.STUDENT);
        em.persist(u);
        var s = new Student(null,login,"Aluno "+n,null,null,1,0);
        s.vincular(u.getId());
        em.persist(s);
        em.flush();
        return new Perfil(Contas.de(u),s);
    }

    private AplicacaoTurma.Publicacao pedido(ContaAutenticada docente,List<UUID> ids) {
        var autor = new Professor(new ProfessorCreate(880000000L+docente.contaId(),"Docente",null,null));
        autor.vincular(docente.contaId());
        em.persist(autor);
        var curso = new Course(new CourseForm(null,UUID.randomUUID().toString(),"Redes",1,List.of()));
        em.persist(curso);
        var q = new QuestionMultipleChoice("Pergunta",PointsEnum.EASY,curso,autor,'A',"Sim","Não",null,null,null);
        em.persist(q);
        em.flush();
        var item = new MontagemProvaService.Item(OrigemQuestao.AVULSA,q.getId().toString());
        return new AplicacaoTurma.Publicacao(new MontagemProvaService.Pedido("Avaliação","Redes",PointsEnum.EASY,
                null,null,LocalDate.now(clock),false,false,List.of(item)),ids);
    }

    private UUID convite(ContaAutenticada u,UUID id) {
        turmas.convite(u,id,LocalDate.now(clock).plusDays(1));
        return UUID.fromString(aplicacoes.detalhe(u,id).turma().convite());
    }

    @Test
    void isolaTurmasERegistraInclusaoPosteriorSemAlterarMatriculasAnteriores() {
        var dono = docente();
        var outro = docente();
        var id = turmas.criar(dono,new GestaoDeTurmas.Cadastro("A","Redes","2026")).id();
        var codigo = convite(dono,id);
        var a = aluno(1);
        var b = aluno(2);
        var fora = aluno(3);
        turmas.entrar(a.conta(),codigo);
        turmas.entrar(a.conta(),codigo);
        assertThat(aplicacoes.detalhe(dono,id).historico()).hasSize(1);
        var solicitacao = pedido(dono,List.of(a.aluno().getId()));
        var prova = aplicacoes.publicar(dono,id,solicitacao).id();
        turmas.entrar(b.conta(),codigo);
        assertThat(aplicacoes.painel(b.conta()).provas()).isEmpty();
        assertThat(provas.listarPublicas(b.aluno().getId())).extracting(ProvaResumoDTO::id).doesNotContain(prova);
        assertThatThrownBy(() -> tentativas.abrir(prova,b.aluno().getId())).isInstanceOf(ProvaAccessDeniedException.class);
        assertThatThrownBy(() -> aplicacoes.detalhe(outro,id)).isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> aplicacoes.publicar(dono,id,solicitacao))
                .isInstanceOf(ProvaConflitoException.class);
        aplicacoes.ajustar(dono,id,prova,b.aluno().getId(),false);
        assertThat(aplicacoes.painel(b.conta()).provas()).hasSize(1);
        turmas.sair(a.conta(),id);
        assertThat(aplicacoes.painel(a.conta()).provas()).hasSize(1);
        turmas.convite(dono,id,null);
        assertThatThrownBy(() -> turmas.entrar(fora.conta(),codigo)).isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> provas.ranking(prova,fora.aluno().getId())).isInstanceOf(ProvaAccessDeniedException.class);
        avisos.lembrar();
        avisos.lembrar();
        assertThat(db.queryForObject("select count(*) from notificacao where chave_dedup=?",Integer.class,"PRAZO:"+prova)).isEqualTo(2);
        assertThat(db.queryForObject("select count(*) from notificacao where chave_dedup=?",Integer.class,"ABERTA:"+prova)).isEqualTo(2);
        aplicacoes.ajustar(dono,id,prova,a.aluno().getId(),true);
        aplicacoes.ajustar(dono,id,prova,b.aluno().getId(),true);
        assertThat(aplicacoes.detalhe(dono,id).aplicacoes().getFirst().adesao()).isNull();
        assertThatThrownBy(() -> tentativas.iniciar(prova,a.aluno().getId())).isInstanceOf(ProvaAccessDeniedException.class);
    }

    @Test
    void calculaAdesaoPorEntregaMesmoEmBrancoEContaAusenciasSoNoFim() {
        var dono = docente();
        var id = turmas.criar(dono,new GestaoDeTurmas.Cadastro("B","Redes","2026")).id();
        var codigo = convite(dono,id);
        List<Perfil> alunos = new ArrayList<>();
        for (int i=0;i<30;i++) {
            var a = aluno(i);
            alunos.add(a);
            turmas.entrar(a.conta(),codigo);
        }
        var solicitacao = pedido(dono,alunos.stream().map(a->a.aluno().getId()).toList());
        var prova = aplicacoes.publicar(dono,id,solicitacao).id();
        var primeiro = alunos.getFirst().aluno();
        tentativas.abrir(prova,primeiro.getId());
        em.flush();
        assertThat(aplicacoes.detalhe(dono,id).aplicacoes().getFirst().participantes())
                .extracting(AplicacaoTurma.Participante::situacao).contains("INICIADO");
        tentativas.responder(prova,new ProvaResponderForm(List.of()),primeiro.getId());
        em.flush();
        for (int i=1;i<25;i++) db.update("""
                insert into prova_submissao(id,acertos,pontuacao,respondido_em,student_id,prova_id)
                values(uuid_to_bin(uuid()),0,0,now(),uuid_to_bin(?),uuid_to_bin(?))
                """,alunos.get(i).aluno().getId().toString(),prova.toString());
        for (int i=28;i<30;i++) aplicacoes.ajustar(dono,id,prova,alunos.get(i).aluno().getId(),true);
        assertThat(aplicacoes.detalhe(dono,id).aplicacoes().getFirst().ausentes()).isZero();
        db.update("update prova set data_encerramento=? where id=uuid_to_bin(?)",LocalDate.now(clock).minusDays(1),prova.toString());
        em.clear();
        var resumo = aplicacoes.detalhe(dono,id).aplicacoes().getFirst();
        assertThat(resumo.ausentes()).isEqualTo(3);
        assertThat(resumo.elegiveis()).isEqualTo(28);
        assertThat(resumo.entregas()).isEqualTo(25);
        assertThat(resumo.adesao()).isEqualTo(89.3);
        var daProva = em.find(Prova.class,prova).getQuestoes().stream().map(ProvaQuestao::getId).toList();
        assertThat(treino.questoes(List.of(1L))).noneMatch(q -> daProva.contains(q.id()));
    }
}
