package com.dat.dateca.avaliacoes.contracts;

import java.util.Optional;
import java.util.UUID;

/** Publicação e versionamento de provas revisadas na Importação. */
public interface PublicacaoExames {
    /** @throws PublicacaoInvalida se a atividade para alunos não puder ser criada */
    PublishedExamResult publicar(ExamPublicationRequest pedido);

    /** Publica o conteúdo como sucessora da prova. A anterior, suas tentativas e notas são preservadas. */
    PublishedExamResult publicarVersao(ExamPublicationRequest pedido, UUID provaAnterior);

    Optional<VersaoImportada> versao(UUID provaId);

    /** Como {@link #versao}, com bloqueio de escrita da prova até o fim da transação em curso, que é obrigatória. */
    Optional<VersaoImportada> reservarVersao(UUID provaId);

    ExamePublicado exame(UUID exameId);

    /** Bloqueia o exame até o fim da transação em curso, que é obrigatória. */
    Optional<ExameReservado> reservarExame(UUID exameId);

    UUID criarAtividade(UUID exameId, ExamPublicationRequest pedido);
}
