package com.dat.dateca.domain.question;

import com.dat.dateca.domain.desempenho.DesempenhoQuestaoRepository;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.user.User;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Banco de questões do painel: questões avulsas e de provas numa lista só, com a dificuldade calibrada pelo
 * histórico de acertos. Admin vê todas as provas; professor, as avulsas e as provas que importou (mesma regra
 * do desempenho da turma).
 */
@Service
public class QuestaoBancoService {

    private static final CalibracaoDificuldade SEM_RESPOSTAS = CalibracaoDificuldade.de(0, 0);

    private final QuestionMultipleChoiceRepository avulsas;
    private final QuestionAnswerResultRepository respostasAvulsas;
    private final ProvaRepository provas;
    private final DesempenhoQuestaoRepository desempenho;

    public QuestaoBancoService(QuestionMultipleChoiceRepository avulsas, QuestionAnswerResultRepository respostasAvulsas,
                               ProvaRepository provas, DesempenhoQuestaoRepository desempenho) {
        this.avulsas = avulsas;
        this.respostasAvulsas = respostasAvulsas;
        this.provas = provas;
        this.desempenho = desempenho;
    }

    @Transactional(readOnly = true)
    public List<QuestaoBancoDTO> listar(User usuario) {
        Set<UUID> provasPermitidas = switch (usuario.getRoles()) {
            case ADMIN -> null;
            case PROFESSOR -> new HashSet<>(provas.idsImportadasPor(usuario.getId()));
            default -> throw new AccessDeniedException("Apenas professores e administradores acessam o banco de questões");
        };

        List<QuestaoBancoDTO> banco = new ArrayList<>();

        Map<Object, CalibracaoDificuldade> porProvaQuestao = calibrar(desempenho.contarPorQuestaoDeProva(FonteDesempenho.REVISAO));
        for (Object[] linha : provas.listarQuestoesParaBanco()) {
            UUID provaId = (UUID) linha[1];
            if (provasPermitidas != null && !provasPermitidas.contains(provaId)) {
                continue;
            }
            UUID questaoId = (UUID) linha[0];
            banco.add(new QuestaoBancoDTO(
                    questaoId.toString(), QuestaoBancoDTO.Origem.PROVA, (Integer) linha[3] + 1, provaId,
                    (String) linha[2], (String) linha[4], (String) linha[5], (PointsEnum) linha[6],
                    porProvaQuestao.getOrDefault(questaoId, SEM_RESPOSTAS)));
        }

        Map<Object, CalibracaoDificuldade> porAvulsa = calibrar(respostasAvulsas.contarPorQuestaoAvulsa());
        for (QuestionMultipleChoice questao : avulsas.findAll()) {
            banco.add(new QuestaoBancoDTO(
                    questao.getId().toString(), QuestaoBancoDTO.Origem.AVULSA, questao.getId().intValue(), null,
                    null, questao.getStatement(), questao.getCourse().getName(), questao.getPointsEnum(),
                    porAvulsa.getOrDefault(questao.getId(), SEM_RESPOSTAS)));
        }

        return banco;
    }

    private static Map<Object, CalibracaoDificuldade> calibrar(List<Object[]> contagens) {
        Map<Object, CalibracaoDificuldade> resultado = new HashMap<>();
        for (Object[] linha : contagens) {
            resultado.put(linha[0], CalibracaoDificuldade.de(
                    ((Number) linha[1]).longValue(), ((Number) linha[2]).longValue()));
        }
        return resultado;
    }
}
