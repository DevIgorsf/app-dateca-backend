package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.contracts.ProvaPublicada;
import com.dat.dateca.avaliacoes.contracts.ProvasPublicadas;
import com.dat.dateca.domain.prova.ProvaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
class ProvasPublicadasJpa implements ProvasPublicadas {
    private final ProvaRepository provas;

    @Override
    @Transactional(readOnly = true)
    public List<ProvaPublicada> todas() {
        return provas.listarPublicadas();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProvaPublicada> importadasPor(long contaId) {
        return provas.listarPublicadas(contaId);
    }
}
