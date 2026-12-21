package com.dat.dateca.domain.notificacao;

import com.dat.dateca.shared.erro.AcessoNegadoException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/** Leitura das notificações do aluno logado. Nenhum método recebe o id de outro aluno. */
@Service
@RequiredArgsConstructor
public class NotificacaoService {

    public static final int LIMITE_PADRAO = 20;
    public static final int LIMITE_MAXIMO = 50;

    private final NotificacaoRepository repository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<NotificacaoDTO> listar(UUID current, Integer limite) {
        int tamanho = limite == null ? LIMITE_PADRAO : Math.max(1, Math.min(LIMITE_MAXIMO, limite));
        return repository.findByDestinatarioIdOrderByCriadaEmDescIdDesc(exigirAluno(current), PageRequest.of(0, tamanho))
                .stream().map(NotificacaoDTO::de).toList();
    }

    @Transactional(readOnly = true)
    public long contarNaoLidas(UUID current) {
        return repository.countByDestinatarioIdAndLidaEmIsNull(exigirAluno(current));
    }

    /** Marcar a notificação de outro aluno, ou uma que não existe, não muda nada e não revela se ela existe. */
    @Transactional
    public void marcarLida(Long id, UUID current) {
        repository.marcarLida(id, exigirAluno(current), clock.instant());
    }

    @Transactional
    public void marcarTodasLidas(UUID current) {
        repository.marcarTodasLidas(exigirAluno(current), clock.instant());
    }

    private UUID exigirAluno(UUID current) {
        if (current == null) {
            throw new AcessoNegadoException("Apenas alunos recebem notificações");
        }
        return current;
    }
}
