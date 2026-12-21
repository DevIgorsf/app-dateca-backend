package com.dat.dateca.importacao.domain;

/** O que a administração faz com um rascunho importado por professor. */
public enum DestinoRascunho {
    /** Passa para a administração, que revisa e publica no banco oficial. */
    OFICIAL,
    /** Vira prova própria do professor, que só ele encontra. */
    DEVOLVER,
    DESCARTAR
}
