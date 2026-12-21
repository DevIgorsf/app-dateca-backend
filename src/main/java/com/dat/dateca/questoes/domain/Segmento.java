package com.dat.dateca.questoes.domain;

/** Área do banco de questões contratada pelos usuários, como Medicina. */
public record Segmento(long id, String nome, String descricao, int ordem, Situacao situacao, long revisao) {

    /** Rascunho só aparece para a administração. Inativo não aceita novas contratações, mas mantém quem já tem acesso. */
    public enum Situacao { RASCUNHO, ATIVO, INATIVO }

    public Segmento {
        nome = nome == null ? "" : nome.strip().replaceAll("\\s+", " ");
        descricao = descricao == null ? "" : descricao.strip();
        if (nome.isEmpty()) throw new IllegalArgumentException("Informe o nome do segmento.");
    }

    public static Segmento novo(String nome, String descricao, int ordem) {
        return new Segmento(0, nome, descricao, ordem, Situacao.RASCUNHO, 0);
    }

    /** @param revisaoExibida versão que a administração estava vendo ao editar */
    public Segmento editar(String nome, String descricao, int ordem, Situacao situacao, long revisaoExibida) {
        if (revisao != revisaoExibida)
            throw new ConflitoDeSegmento("O segmento mudou desde que foi aberto. Atualize a lista e confira antes de salvar.");
        if (situacao == Situacao.RASCUNHO && this.situacao != Situacao.RASCUNHO)
            throw new ConflitoDeSegmento("Um segmento já ativado não volta a rascunho. Use a situação inativo.");
        return new Segmento(id, nome, descricao, ordem, situacao, revisao + 1);
    }

    public String resumo() {
        return nome + " · " + situacao + " · ordem " + ordem + (descricao.isEmpty() ? "" : " · " + descricao);
    }
}
