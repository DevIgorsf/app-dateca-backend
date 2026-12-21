package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.application.RegistroTentativas;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaSubmissao;
import com.dat.dateca.domain.prova.ProvaSubmissaoRepository;
import com.dat.dateca.domain.prova.ProvaTentativa;
import com.dat.dateca.domain.prova.ProvaTentativaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RegistroTentativasJpa implements RegistroTentativas {
    private final ProvaRepository provas;
    private final ProvaTentativaRepository tentativas;
    private final ProvaSubmissaoRepository submissoes;

    @Override
    public Optional<Prova> prova(UUID id) {
        return provas.findById(id);
    }

    @Override
    public Optional<Prova> travarProva(UUID id) {
        return provas.findLockedById(id);
    }

    @Override
    public Optional<ProvaTentativa> tentativa(UUID prova, UUID aluno) {
        return tentativas.findByProvaIdAndStudentId(prova, aluno);
    }

    @Override
    public Optional<ProvaTentativa> tentativa(UUID id) {
        return tentativas.findById(id);
    }

    @Override
    public ProvaTentativa iniciar(ProvaTentativa tentativa) {
        return tentativas.save(tentativa);
    }

    @Override
    public void descartar(ProvaTentativa tentativa) {
        tentativas.delete(tentativa);
    }

    @Override
    public boolean respondeu(UUID prova, UUID aluno) {
        return submissoes.existsByProva_IdAndStudentId(prova, aluno);
    }

    @Override
    public long vagasOcupadas(UUID prova) {
        return submissoes.countByProva_Id(prova) + tentativas.countByProvaIdAndFinalizadaEmIsNull(prova);
    }

    @Override
    public ProvaSubmissao registrar(ProvaSubmissao submissao) {
        return submissoes.save(submissao);
    }

    @Override
    public Optional<ProvaSubmissao> submissao(UUID prova, UUID aluno) {
        return submissoes.findByProva_IdAndStudentId(prova, aluno);
    }
}
