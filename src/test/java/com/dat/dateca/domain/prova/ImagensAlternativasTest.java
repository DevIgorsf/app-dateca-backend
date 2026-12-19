package com.dat.dateca.domain.prova;

import com.dat.dateca.exam.domain.ExamQuestion;
import com.dat.dateca.exam.domain.ExamQuestionImage;
import com.dat.dateca.shared.storage.FileStoragePort;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ImagensAlternativasTest {
    @Test
    void imagemSegueOTextoQuandoAOrdemMudaPorAluno() {
        var storage = mock(FileStoragePort.class);
        when(storage.load("figura")).thenReturn(new byte[]{1});
        var prova = new Prova();
        prova.registrarMontagem(1L, true);
        var q = new ProvaQuestao(prova, new ProvaQuestaoForm("Pergunta", "Com figura", "Outra", null, null, null, 'A', null), 0);
        var origem = new ExamQuestion(1, "Pergunta", 'A', 1, 0);
        var imagem = new ExamQuestionImage("figura", "image/png", 0);
        imagem.setAlternativeLabel('A');
        origem.addImage(imagem);
        q.vincularOrigem(origem);

        var posicoes = new HashSet<Character>();
        for (int i = 0; i < 32; i++) {
            var item = ProvaQuestaoAlunoDTO.de(q, storage, new UUID(0, i));
            char letra = item.alternativeA().equals("Com figura") ? 'A' : 'B';
            posicoes.add(letra);
            assertThat(item.imagens()).isEmpty();
            assertThat(item.imagensAlternativas()).containsOnlyKeys(letra);
            assertThat(item.imagensAlternativas().get(letra)).containsExactly("data:image/png;base64,AQ==");
        }
        assertThat(posicoes).containsExactlyInAnyOrder('A', 'B');
    }
}
