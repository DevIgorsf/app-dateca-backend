package com.dat.dateca.instituicoes.application;

import com.dat.dateca.instituicoes.contracts.VagasInstitucionais;
import com.dat.dateca.instituicoes.domain.Contrato;
import com.dat.dateca.instituicoes.domain.Instituicao;
import com.dat.dateca.instituicoes.domain.PapelNaInstituicao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/** A vaga aceita vale enquanto houver contrato vigente. O último dia do contrato vale inteiro, no fuso dos alunos. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VagasDasInstituicoes implements VagasInstitucionais {
    private final RegistroPessoas pessoas;
    private final RegistroInstituicoes instituicoes;
    private final Clock clock;

    @Override
    public Optional<Vaga> daConta(long conta, Instant agora) {
        return pessoas.participacao(conta).filter(m -> m.papel().ocupaVaga()).map(m -> {
            var tipo = m.papel() == PapelNaInstituicao.PROFESSOR ? Tipo.PROFESSOR : Tipo.ALUNO;
            String nome = instituicoes.instituicao(m.instituicao()).map(Instituicao::nome).orElse("Instituição");
            return vigente(m.instituicao(), agora)
                    .map(c -> new Vaga(conta, m.instituicao(), nome, tipo, fim(c), c.segmentos()))
                    .orElseGet(() -> new Vaga(conta, m.instituicao(), nome, tipo, null, null));
        });
    }

    /** O contrato vigente da instituição em {@code agora}. */
    Optional<Contrato> vigente(long instituicao, Instant agora) {
        var hoje = LocalDate.ofInstant(agora, clock.getZone());
        return instituicoes.contratos(instituicao).stream().filter(c -> c.situacao(hoje) == Contrato.Situacao.VIGENTE).findFirst();
    }

    /** Fim exclusivo: o começo do dia seguinte ao último. */
    Instant fim(Contrato contrato) {
        return contrato.fim().plusDays(1).atStartOfDay(clock.getZone()).toInstant();
    }
}
