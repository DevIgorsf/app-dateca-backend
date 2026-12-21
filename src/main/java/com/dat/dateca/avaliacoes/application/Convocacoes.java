package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.CategoriaAviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import com.dat.dateca.domain.prova.Prova;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Convoca alunos para provas de turma e avisa cada um deles. */
@Service
@RequiredArgsConstructor
public class Convocacoes {
    private final RegistroAplicacoes registro;
    private final EnvioAvisos avisos;
    private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    public void incluir(Prova prova, UUID aluno, long autor) {
        registro.convocar(prova.getId(), aluno, autor);
        boolean futura = "Agendado".equals(prova.getStatusCalculado(clock));
        avisos.enviar(List.of(aluno), new Aviso(
                futura ? CategoriaAviso.PROVA_AGENDADA : CategoriaAviso.PROVA_PUBLICADA, "Nova avaliação da turma",
                prova.getTitulo() + (futura ? " · Abertura em " + prova.getDataAbertura() : " já está disponível."),
                "/client/turmas", (futura ? "AGENDADA:" : "ABERTA:") + prova.getId()));
    }

    /** O encerramento é no fim do dia de Brasília. A chave por prova impede que o aluno receba o lembrete duas vezes. */
    @Transactional
    public void lembrar() {
        registro.pendentesNoUltimoDia(LocalDate.now(clock)).forEach(l -> avisos.enviar(List.of(l.aluno()),
                new Aviso(CategoriaAviso.PROVA_PRAZO, "Último dia para entregar",
                        l.titulo() + " encerra hoje, no horário de Brasília.", "/client/turmas", "PRAZO:" + l.prova())));
    }
}
