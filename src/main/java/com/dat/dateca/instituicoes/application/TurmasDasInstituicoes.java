package com.dat.dateca.instituicoes.application;

import com.dat.dateca.academico.contracts.InstituicoesDasTurmas;
import com.dat.dateca.instituicoes.domain.Instituicao;
import com.dat.dateca.instituicoes.domain.Membro;
import com.dat.dateca.instituicoes.domain.PapelNaInstituicao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Collection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Participações que as turmas da instituição consultam (I4). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TurmasDasInstituicoes implements InstituicoesDasTurmas {
    private final RegistroPessoas pessoas;
    private final RegistroInstituicoes instituicoes;
    private final VagasDasInstituicoes vagas;
    private final Clock clock;

    @Override
    public Optional<Vinculo> vaga(long conta) {
        return pessoas.participacao(conta).filter(m -> m.papel().ocupaVaga()).map(this::vinculo);
    }

    @Override
    public Optional<Vinculo> gestao(long conta) {
        return pessoas.participacao(conta).filter(m -> m.papel() == PapelNaInstituicao.GESTOR).map(this::vinculo);
    }

    @Override
    public Map<Long, String> nomes(Collection<Long> ids) {
        var nomes = new HashMap<Long, String>();
        for (long id : ids) instituicoes.instituicao(id).ifPresent(i -> nomes.put(id, i.nome()));
        return nomes;
    }

    @Override
    public List<Gestor> gestoresComContratoVigente() {
        var agora = clock.instant();
        List<Gestor> gestores = new ArrayList<>();
        for (Instituicao inst : instituicoes.instituicoes()) {
            if (vagas.vigente(inst.id(), agora).isEmpty()) continue;
            for (Membro m : pessoas.membros(inst.id())) {
                if (m.papel() == PapelNaInstituicao.GESTOR && m.email() != null && !m.email().isBlank()) {
                    gestores.add(new Gestor(inst.id(), inst.nome(), m.conta(), m.nome(), m.email()));
                }
            }
        }
        return gestores;
    }

    private Vinculo vinculo(Membro m) {
        String nome = instituicoes.instituicao(m.instituicao()).map(Instituicao::nome).orElse("Instituição");
        return new Vinculo(m.instituicao(), nome, vagas.vigente(m.instituicao(), clock.instant()).isPresent());
    }
}
