package com.dat.dateca.domain.ranking;

import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.academico.contracts.PontuacaoDeAlunos;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.social.contracts.Amizades;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RankingService {
    private final PerfisDeAlunos perfis;
    private final PontuacaoDeAlunos pontuacao;
    private final Amizades amizades;

    public RankingResponseDTO getFriendsRanking(UUID aluno, Pageable pageable) {
        if (aluno == null) throw new AcessoNegadoException("Apenas alunos participam do ranking");
        List<UUID> participantes = new ArrayList<>(amizades.amigosDe(aluno));
        participantes.add(aluno);
        participantes = new ArrayList<>(perfis.visiveisNoRanking(participantes, aluno));

        var pagina = pontuacao.ranking(participantes, pageable.getPageNumber(), pageable.getPageSize());
        List<RankingItemDTO> itens = new ArrayList<>(pagina.alunos().size());
        for (var perfil : pagina.alunos()) {
            itens.add(new RankingItemDTO((int) (pageable.getOffset() + itens.size() + 1), perfil.id(), perfil.nome(),
                    perfil.pontos()));
        }
        Page<RankingItemDTO> ranking = new PageImpl<>(itens, pageable, pagina.total());

        var atual = perfis.perfil(aluno).orElseThrow();
        return new RankingResponseDTO(new CurrentUserRankingDTO(aluno, pontuacao.posicao(atual, participantes),
                atual.pontos()), ranking);
    }
}
