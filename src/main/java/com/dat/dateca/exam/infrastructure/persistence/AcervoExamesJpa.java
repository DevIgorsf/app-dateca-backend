package com.dat.dateca.exam.infrastructure.persistence;

import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.exam.application.AcervoExames;
import com.dat.dateca.exam.domain.Exam;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class AcervoExamesJpa implements AcervoExames {
    private final ExamRepository exames;
    private final ProvaRepository provas;

    @Override
    public Exam gravar(Exam exame) {
        return exames.save(exame);
    }

    @Override
    public Optional<Exam> exame(UUID id) {
        return exames.findById(id);
    }

    @Override
    public Optional<Exam> travarExame(UUID id) {
        return exames.findLockedById(id);
    }

    @Override
    public Prova gravar(Prova prova) {
        return provas.save(prova);
    }

    @Override
    public Optional<Prova> prova(UUID id) {
        return provas.findById(id);
    }

    @Override
    public Optional<Prova> travarProva(UUID id) {
        return provas.findLockedById(id);
    }

    @Override
    public Optional<UUID> atividadeDoExame(UUID exameId) {
        return provas.atividadesDoExame(exameId).stream().findFirst();
    }
}
