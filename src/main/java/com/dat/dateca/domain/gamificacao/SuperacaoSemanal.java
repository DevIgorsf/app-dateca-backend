package com.dat.dateca.domain.gamificacao;

import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.aprendizado.contracts.DesempenhoRegistrado;
import com.dat.dateca.aprendizado.contracts.EstudoDoAluno;
import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.CategoriaAviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import com.dat.dateca.social.contracts.Amizades;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Avisa os amigos que o aluno acabou de passar no ranking semanal de acertos. */
@Service
@RequiredArgsConstructor
public class SuperacaoSemanal {
    private final EstudoDoAluno estudo;
    private final Amizades amizades;
    private final PerfisDeAlunos alunos;
    private final EnvioAvisos avisos;
    private final Clock clock;

    /**
     * Compara os acertos da semana do aluno antes e depois das respostas novas. Cada amigo que tinha acertos e ficou
     * para trás recebe um aviso, no máximo um por amigo e semana.
     */
    @Transactional
    public int avisar(UUID alunoId, List<DesempenhoRegistrado.Resposta> respostas) {
        LocalDate hoje = LocalDate.now(clock);
        LocalDate inicio = GamificacaoService.inicioDaSemana(hoje);
        LocalDate fim = inicio.plusDays(6);
        List<UUID> novas = respostas.stream()
                .filter(r -> r.aluno().equals(alunoId) && r.acertou() && r.respondida() && !r.revisao()
                        && !r.dia().isBefore(inicio) && !r.dia().isAfter(fim))
                .map(DesempenhoRegistrado.Resposta::id)
                .toList();
        if (novas.isEmpty()) {
            return 0;
        }
        List<UUID> amigos = amizades.amigosDe(alunoId);
        if (amigos.isEmpty() || !alunos.ocultosNoRanking(List.of(alunoId)).isEmpty()) {
            return 0;
        }
        long antes = estudo.acertosExceto(alunoId, inicio, fim, hoje, novas);
        long depois = estudo.acertosExceto(alunoId, inicio, fim, hoje, List.of());
        if (depois <= antes) {
            return 0;
        }
        Map<UUID, Long> acertos = estudo.noPeriodo(amigos, inicio, fim, hoje).stream()
                .collect(Collectors.toMap(EstudoDoAluno.Periodo::aluno, EstudoDoAluno.Periodo::acertos));
        List<UUID> superados = amigos.stream()
                .filter(amigo -> {
                    long dele = acertos.getOrDefault(amigo, 0L);
                    return dele > 0 && dele >= antes && dele < depois;
                })
                .toList();
        if (superados.isEmpty()) {
            return 0;
        }
        String nome = alunos.primeiroNome(alunoId);
        String semana = inicio.get(IsoFields.WEEK_BASED_YEAR) + "-W" + inicio.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        return avisos.enviar(superados, new Aviso(CategoriaAviso.AMIGO_SUPEROU_SEMANA,
                nome + " passou você na semana",
                nome + " está com " + depois + " acertos nesta semana.",
                "/client/pontuacao",
                "SUPEROU:" + alunoId + ":SEMANA:" + semana));
    }
}
