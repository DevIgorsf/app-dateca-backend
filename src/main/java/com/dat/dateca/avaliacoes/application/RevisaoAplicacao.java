package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.avaliacoes.contracts.CorrecaoDeDesempenho;
import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.CategoriaAviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaConflitoException;
import com.dat.dateca.domain.prova.ProvaInvalidaException;
import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.prova.ProvaSubmissao;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Decide um relato sobre uma questão já aplicada. A prévia mostra o impacto nas entregas; publicar exige que ele
 * ainda seja o mesmo e, então, corrige notas, desempenho e caderno na mesma transação.
 */
@Service
@RequiredArgsConstructor
@Transactional(isolation = Isolation.READ_COMMITTED)
public class RevisaoAplicacao {
    private final RegistroRevisoes registro;
    private final RegistroTentativas provas;
    private final CorrecaoDeDesempenho desempenho;
    private final AlunosDaConta alunos;
    private final EnvioAvisos avisos;
    private final Clock clock;

    public enum Tipo { TEXTO, FUTURA, GABARITO, ANULAR, DESCARTAR }
    public record Proposta(@NotNull Tipo tipo, Character alternativa, @Size(max=10000) String enunciado,
                           @NotBlank @Size(max=1200) String parecer, @NotBlank @Size(max=1200) String comunicado) {
        boolean recalcula() { return tipo == Tipo.GABARITO || tipo == Tipo.ANULAR; }
    }
    public record Previa(int rodada, long ultimaRevisao, UUID prova, int versao, String turma,
                         Character anterior, int entregas, int aumentos, int reducoes, int pontosPorQuestao,
                         @NotNull @Valid Proposta proposta) {}
    public record DecisaoDocente(long id, long relato, String titulo, int versao, int numero, String turma,
                                  String tipo, String parecer, String comunicado, int entregas, int aumentos,
                                  int reducoes, long aprovador, LocalDateTime data) {}

    public record Historico(long id, long relato, String titulo, int versao, int numero, String turma, String tipo,
                            String comunicado, Integer antes, Integer depois, LocalDateTime data) {}
    private record Contexto(Prova prova, ProvaQuestao questao, RegistroRevisoes.Relato relato) {}
    private record Mudanca(ProvaSubmissao entrega, int delta) {}
    private record Calculo(Previa previa, List<Mudanca> mudancas) {}

    private Contexto contexto(ContaAutenticada conta, long id) {
        var prova = registro.provaDoRelato(id).flatMap(provas::travarProva).orElseThrow(ProvaAccessDeniedException::new);
        if (conta.papel()!=Papel.ADMIN && (conta.papel()!=Papel.PROFESSOR ||
                !Long.valueOf(conta.contaId()).equals(prova.getUsuarioImportadorId()))) throw new ProvaAccessDeniedException();
        var relato = registro.travar(id, prova.getId());
        var questao = prova.getQuestoes().stream().filter(q -> q.getId().equals(relato.questao())).findFirst().orElseThrow();
        return new Contexto(prova, questao, relato);
    }

    public Previa simular(ContaAutenticada conta, long id, Proposta proposta) {
        return calcular(contexto(conta,id),proposta).previa();
    }

    private Calculo calcular(Contexto c, Proposta p) {
        if (!c.relato().aberto()) throw new ProvaConflitoException("Este relato já foi concluído.");
        var q=c.questao();
        if (p.tipo()==Tipo.FUTURA || p.tipo()==Tipo.GABARITO) {
            if (p.alternativa()==null || "ABCDE".indexOf(p.alternativa())<0 || !q.possuiAlternativa(p.alternativa()))
                throw new ProvaInvalidaException("Escolha uma alternativa existente.");
        } else if (p.alternativa()!=null) throw new ProvaInvalidaException("Alternativa inesperada.");
        if (p.tipo()==Tipo.TEXTO && (p.enunciado()==null || p.enunciado().isBlank()))
            throw new ProvaInvalidaException("Informe o enunciado corrigido.");
        var lista=registro.entregas(c.prova().getId());
        List<Mudanca> mudancas=new ArrayList<>();
        int mais=0, menos=0;
        if (p.recalcula()) for (var s:lista) {
            Character resposta=null;
            for (var r:s.getRespostas()) if (q.getId().equals(r.getProvaQuestaoId())) resposta=r.getRespostaEscolhida();
            boolean acertou=p.tipo()==Tipo.ANULAR || p.alternativa().equals(resposta);
            int delta=Boolean.compare(acertou,q.acertou(resposta));
            if (delta>0) mais++;
            if (delta<0) menos++;
            mudancas.add(new Mudanca(s,delta));
        }
        return new Calculo(new Previa(c.relato().rodada(),registro.ultimaRevisao(c.prova().getId()),c.prova().getId(),
                c.prova().getVersao(),c.relato().turma(),q.getCorrectAnswer(),lista.size(),mais,menos,
                c.prova().pesoPorAcerto(),p),mudancas);
    }

    public void publicar(ContaAutenticada conta, long id, Previa confirmada) {
        var c=contexto(conta,id);
        if (registro.publicada(id,confirmada.rodada())) return;
        var calculo=calcular(c,confirmada.proposta());
        if (!calculo.previa().equals(confirmada))
            throw new ProvaConflitoException("Os dados da aplicação mudaram. Simule novamente.");
        var p=confirmada.proposta();
        var q=c.questao();
        long revisao=registro.publicar(new RegistroRevisoes.Decisao(id,c.prova().getId(),c.prova().getTitulo(),
                conta.contaId(),q.getCorrectAnswer(),confirmada));
        if (p.recalcula()) q.corrigirGabarito(p.alternativa());
        Set<UUID> destinatarios=new HashSet<>();
        registro.alunoDoRelato(id).ifPresent(destinatarios::add);
        var visivel=c.prova().gabaritoVisivelAPartir(clock);
        for (var m:calculo.mudancas()) {
            var s=m.entrega();
            int antes=s.getPontuacao();
            if (m.delta()!=0) {
                s.ajustarAcertos(m.delta());
                if (!desempenho.corrigir(s.getId(),q.getId(),m.delta()>0,visivel))
                    throw new ProvaConflitoException("Entrega sem desempenho. Reprocesse o histórico antes de corrigir.");
            }
            registro.registrarNota(revisao,s.getId(),s.getStudentId(),antes,s.getPontuacao());
            destinatarios.add(s.getStudentId());
        }
        avisos.enviar(destinatarios,new Aviso(CategoriaAviso.REVISAO_PUBLICADA,"Análise concluída",
                "Consulte o histórico de correções da prova.","/client/revisoes","REVISAO:"+revisao));
    }

    @Transactional(readOnly=true)
    public List<DecisaoDocente> historico(ContaAutenticada conta) {
        if (conta.papel()!=Papel.ADMIN && conta.papel()!=Papel.PROFESSOR) throw new ProvaAccessDeniedException();
        return registro.decisoes(conta.papel()==Papel.ADMIN,conta.contaId());
    }

    @Transactional(readOnly=true)
    public List<Historico> minhas(ContaAutenticada conta) {
        return registro.doAluno(alunos.alunoDaConta(conta).orElseThrow(ProvaAccessDeniedException::new),conta.contaId());
    }
}
