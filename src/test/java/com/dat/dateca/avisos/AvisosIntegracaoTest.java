package com.dat.dateca.avisos;

import com.dat.dateca.Contas;
import com.dat.dateca.academico.application.CatalogoDeFaculdades;
import com.dat.dateca.academico.application.GestaoDeTurmas;
import com.dat.dateca.academico.application.RegistroFaculdades.Dados;
import com.dat.dateca.avisos.application.AvisosNoCelular;
import com.dat.dateca.avisos.application.CaixaDeAvisos;
import com.dat.dateca.avisos.application.Destinatarios;
import com.dat.dateca.avisos.application.EntregaDeAvisos;
import com.dat.dateca.avisos.application.EntregaPush;
import com.dat.dateca.avisos.application.RegistroInscricoes;
import com.dat.dateca.avisos.application.RegistroNotificacoes;
import com.dat.dateca.avisos.application.RegistroPreferencias;
import com.dat.dateca.identidade.contracts.ContasPorPapel;
import com.dat.dateca.avisos.application.LimpezaDeAvisos;
import com.dat.dateca.avisos.application.PreferenciasDeAvisos;
import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.CategoriaAviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import com.dat.dateca.avisos.domain.AvisoInvalido;
import com.dat.dateca.avisos.domain.Categoria;
import com.dat.dateca.avisos.domain.Destinatario;
import com.dat.dateca.avisos.domain.InscricaoPush;
import com.dat.dateca.avisos.domain.MensagemPush;
import com.dat.dateca.avisos.domain.Notificacao;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Central de avisos do aluno e do painel, escolhas do que receber, fila do celular e limpeza. O serviço de push do
 * navegador é simulado; a cifra e a assinatura têm teste próprio. Desfeito no fim.
 */
@SpringBootTest
@Transactional
class AvisosIntegracaoTest {

    @Autowired RegistroNotificacoes notificacoes;
    @Autowired RegistroPreferencias registroDePreferencias;
    @Autowired RegistroInscricoes inscricoes;
    @Autowired ContasPorPapel papeis;
    @Autowired CaixaDeAvisos caixa;
    @Autowired Destinatarios destinatarios;
    @Autowired PreferenciasDeAvisos preferencias;
    @Autowired LimpezaDeAvisos limpeza;
    @Autowired GestaoDeTurmas turmas;
    @Autowired CatalogoDeFaculdades faculdades;
    @Autowired JdbcTemplate db;
    @Autowired EntityManager em;
    @Autowired Clock clock;
    /** Sem @MockitoBean: um contexto Spring a mais estoura as conexões do MySQL na suíte inteira. */
    private final EntregaPush push = mock(EntregaPush.class);
    private EnvioAvisos envio;
    private AvisosNoCelular celular;

    private final long base = ThreadLocalRandom.current().nextLong(100_000_000L, 800_000_000L);
    private final String marca = UUID.randomUUID().toString().substring(0, 8);

    record Aluno(ContaAutenticada conta, Destinatario.Aluno caixa) {}

    @BeforeEach
    void pushConfigurado() {
        envio = new EntregaDeAvisos(notificacoes, registroDePreferencias, push, papeis, clock);
        celular = new AvisosNoCelular(inscricoes, notificacoes, push, clock);
        when(push.chavePublica()).thenReturn(Optional.of("chave-publica-de-teste"));
        when(push.entregar(any(), any())).thenReturn(EntregaPush.Resultado.ENTREGUE);
    }

    @Test
    void painelTemCaixaPropriaSeparadaDaDoAluno() {
        var professor = conta(RoleEnum.PROFESSOR);
        var gestor = conta(RoleEnum.GESTOR);
        var ana = aluno(1, "Ana");
        var caixaDoProfessor = destinatarios.da(professor);
        assertThat(caixaDoProfessor).isEqualTo(new Destinatario.Conta(professor.contaId()));
        assertThat(destinatarios.da(ana.conta())).isEqualTo(ana.caixa());

        var aviso = new Aviso(CategoriaAviso.ALUNO_ENTROU_NA_TURMA, "Aluno novo", "Ana entrou.", "/admin/turmas",
                "TESTE:" + marca);
        assertThat(envio.enviarAsContas(List.of(professor.contaId(), professor.contaId()), aviso)).isEqualTo(1);
        assertThat(envio.enviarAsContas(List.of(professor.contaId()), aviso)).as("mesma chave").isZero();

        assertThat(caixa.listar(caixaDoProfessor, null)).singleElement().satisfies(n -> {
            assertThat(n.categoria()).isEqualTo(Categoria.ALUNO_ENTROU_NA_TURMA);
            assertThat(n.link()).isEqualTo("/admin/turmas");
            assertThat(n.lida()).isFalse();
        });
        assertThat(caixa.listar(destinatarios.da(gestor), null)).isEmpty();
        assertThat(caixa.listar(ana.caixa(), null)).isEmpty();

        caixa.marcarLida(destinatarios.da(gestor), caixa.listar(caixaDoProfessor, null).getFirst().id());
        assertThat(caixa.naoLidas(caixaDoProfessor)).as("o gestor não marca a caixa do professor").isEqualTo(1);
        caixa.marcarTodasLidas(caixaDoProfessor);
        assertThat(caixa.naoLidas(caixaDoProfessor)).isZero();

        assertThatThrownBy(() -> envio.enviar(List.of(ana.caixa().id()), aviso))
                .as("categoria do painel não vai ao aluno").isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> envio.enviarAoPapel(Papel.STUDENT, aviso)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void administracaoRecebeSugestaoDeFaculdadeEProfessorAEntradaNaTurma() {
        var admin = conta(RoleEnum.ADMIN);
        var bia = aluno(2, "Bia");
        faculdades.sugerir(bia.conta(), new Dados("Faculdade Avisada " + marca, null, "Natal", "RN"));
        faculdades.sugerir(aluno(3, "Caio").conta(), new Dados("faculdade avisada " + marca, null, null, null));
        assertThat(caixa.listar(destinatarios.da(admin), 50))
                .filteredOn(n -> n.categoria() == Categoria.FACULDADE_SUGERIDA)
                .as("a segunda sugestão do mesmo nome não avisa de novo").singleElement()
                .satisfies(n -> assertThat(n.mensagem()).isEqualTo("Faculdade Avisada " + marca + " (RN) aguarda aprovação no catálogo."));

        var professor = conta(RoleEnum.PROFESSOR);
        var turma = turmas.criar(professor, new GestaoDeTurmas.Cadastro("Turma " + marca, "Clínica", "2026.2"));
        turmas.convite(professor, turma.id(), LocalDate.now(clock).plusDays(5));
        UUID codigo = UUID.fromString(turmas.listar(professor).stream().filter(t -> t.id().equals(turma.id()))
                .findFirst().orElseThrow().convite());
        turmas.entrar(bia.conta(), codigo);
        turmas.sair(bia.conta(), turma.id());
        turmas.entrar(bia.conta(), codigo);

        assertThat(caixa.listar(destinatarios.da(professor), null)).singleElement().satisfies(n -> {
            assertThat(n.categoria()).isEqualTo(Categoria.ALUNO_ENTROU_NA_TURMA);
            assertThat(n.mensagem()).isEqualTo("Bia entrou na turma Turma " + marca + " pelo convite.");
        });
    }

    @Test
    void quemSilenciaNaoRecebeMasOsObrigatoriosSempreChegam() {
        var ana = aluno(4, "Ana");
        var bia = aluno(5, "Bia");
        assertThat(preferencias.de(ana.caixa()).itens()).extracting(i -> i.categoria())
                .containsExactlyElementsOf(Categoria.doPublico(Categoria.Publico.ALUNO));
        preferencias.alterar(ana.caixa(), Categoria.AMIGO_SUPEROU_PROVA, false);
        preferencias.alterar(ana.caixa(), Categoria.PROVA_PUBLICADA, false);
        assertThatThrownBy(() -> preferencias.alterar(ana.caixa(), Categoria.PROVA_PRAZO, false))
                .isInstanceOf(AvisoInvalido.class);
        assertThatThrownBy(() -> preferencias.alterar(ana.caixa(), Categoria.CONVITE_ACEITO, false))
                .as("categoria de outro público").isInstanceOf(AvisoInvalido.class);
        assertThat(preferencias.de(ana.caixa()).recebe(Categoria.AMIGO_SUPEROU_PROVA)).isFalse();

        var ambas = List.of(ana.caixa().id(), bia.caixa().id());
        assertThat(envio.enviar(ambas, aviso(CategoriaAviso.AMIGO_SUPEROU_PROVA, "SUPEROU"))).isEqualTo(1);
        assertThat(envio.enviar(ambas, aviso(CategoriaAviso.PROVA_PRAZO, "PRAZO"))).isEqualTo(2);
        envio.enviarATodos(null, aviso(CategoriaAviso.PROVA_PUBLICADA, "TODOS"));
        assertThat(categorias(ana)).containsExactlyInAnyOrder(Categoria.PROVA_PRAZO);
        assertThat(categorias(bia)).containsExactlyInAnyOrder(Categoria.AMIGO_SUPEROU_PROVA, Categoria.PROVA_PRAZO,
                Categoria.PROVA_PUBLICADA);

        preferencias.alterar(ana.caixa(), Categoria.AMIGO_SUPEROU_PROVA, true);
        assertThat(envio.enviar(ambas, aviso(CategoriaAviso.AMIGO_SUPEROU_PROVA, "SUPEROU2"))).isEqualTo(2);
    }

    @Test
    void conviteDeDueloVaiAoCelularUmaVezEOEnderecoCanceladoSai() {
        var ana = aluno(6, "Ana");
        var bia = aluno(7, "Bia");
        var celularDaAna = inscricao("https://fcm.googleapis.com/fcm/send/ana-" + marca);
        var vencido = inscricao("https://updates.push.services.mozilla.com/wpush/v2/ana-" + marca);
        celular.inscrever(ana.caixa(), celularDaAna);
        celular.inscrever(ana.caixa(), vencido);
        when(push.entregar(argThat(i -> i != null && i.endpoint().equals(vencido.endpoint())), any()))
                .thenReturn(EntregaPush.Resultado.EXPIRADA);
        assertThatThrownBy(() -> destinatarios.aluno(conta(RoleEnum.PROFESSOR))).isInstanceOf(AcessoNegadoException.class);

        envio.enviar(List.of(ana.caixa().id(), bia.caixa().id()), aviso(CategoriaAviso.DUELO_CONVITE, "DUELO"));
        envio.enviar(List.of(ana.caixa().id()), aviso(CategoriaAviso.AMIGO_SUPEROU_SEMANA, "SEMANA"));

        assertThat(celular.entregarPendentes()).as("só o duelo tem push, e só a Ana tem aparelho").isEqualTo(1);
        var mensagem = ArgumentCaptor.forClass(MensagemPush.class);
        verify(push).entregar(argThat(i -> i != null && i.endpoint().equals(celularDaAna.endpoint())), mensagem.capture());
        assertThat(mensagem.getValue().categoria()).isEqualTo(Categoria.DUELO_CONVITE);
        assertThat(mensagem.getValue().link()).isEqualTo("/client/duelo");
        assertThat(db.queryForObject("select count(*) from inscricao_push where endpoint = ?", Integer.class,
                vencido.endpoint())).as("o serviço disse que a inscrição venceu").isZero();
        assertThat(celular.entregarPendentes()).as("a fila já foi esvaziada").isZero();

        celular.cancelar(bia.caixa(), celularDaAna.endpoint());
        assertThat(db.queryForObject("select count(*) from inscricao_push where endpoint = ?", Integer.class,
                celularDaAna.endpoint())).as("só a dona cancela").isEqualTo(1);
        celular.cancelar(ana.caixa(), celularDaAna.endpoint());
        assertThat(db.queryForObject("select count(*) from inscricao_push where endpoint = ?", Integer.class,
                celularDaAna.endpoint())).isZero();
    }

    @Test
    void pushAntigoSaiDaFilaSemEnvioEOServidorSemChavesNaoEnfileira() {
        var ana = aluno(8, "Ana");
        celular.inscrever(ana.caixa(), inscricao("https://fcm.googleapis.com/fcm/send/velho-" + marca));
        envio.enviar(List.of(ana.caixa().id()), aviso(CategoriaAviso.DUELO_CONVITE, "VELHO"));
        db.update("update notificacao set criada_em = ? where destinatario_id = uuid_to_bin(?)",
                Timestamp.from(clock.instant().minus(Duration.ofMinutes(30))), ana.caixa().id().toString());
        assertThat(celular.entregarPendentes()).isZero();
        verify(push, never()).entregar(any(), any());

        when(push.chavePublica()).thenReturn(Optional.empty());
        envio.enviar(List.of(ana.caixa().id()), aviso(CategoriaAviso.DUELO_CONVITE, "SEM-CHAVE"));
        assertThat(db.queryForObject("select count(*) from notificacao where destinatario_id = uuid_to_bin(?) "
                + "and push_pendente", Integer.class, ana.caixa().id().toString())).isZero();
        assertThatThrownBy(() -> celular.inscrever(ana.caixa(), inscricao("https://fcm.googleapis.com/fcm/send/x")))
                .isInstanceOf(AvisoInvalido.class);
    }

    @Test
    void limpezaApagaLidasDe90DiasENaoLidasDe180() {
        var ana = aluno(9, "Ana");
        for (String chave : List.of("LIDA-100", "LIDA-30", "NAO-LIDA-100", "NAO-LIDA-200"))
            envio.enviar(List.of(ana.caixa().id()), aviso(CategoriaAviso.PROVA_PRAZO, chave));
        envelhecer(ana, "LIDA-100", 100, true);
        envelhecer(ana, "LIDA-30", 30, true);
        envelhecer(ana, "NAO-LIDA-100", 100, false);
        envelhecer(ana, "NAO-LIDA-200", 200, false);

        assertThat(limpeza.limpar()).isGreaterThanOrEqualTo(2);
        assertThat(caixa.listar(ana.caixa(), 50)).extracting(Notificacao::titulo)
                .containsExactlyInAnyOrder("LIDA-30", "NAO-LIDA-100");
    }

    private void envelhecer(Aluno aluno, String chave, int dias, boolean lida) {
        var quando = Timestamp.from(clock.instant().minus(Duration.ofDays(dias)));
        db.update("update notificacao set criada_em = ?, lida_em = ? where destinatario_id = uuid_to_bin(?) and chave_dedup = ?",
                quando, lida ? quando : null, aluno.caixa().id().toString(), marca + chave);
    }

    private List<Categoria> categorias(Aluno aluno) {
        return caixa.listar(aluno.caixa(), 50).stream().map(Notificacao::categoria).toList();
    }

    private Aviso aviso(CategoriaAviso categoria, String chave) {
        return new Aviso(categoria, chave, "Mensagem " + chave, categoria == CategoriaAviso.DUELO_CONVITE ? "/client/duelo" : null,
                marca + chave);
    }

    private static InscricaoPush inscricao(String endpoint) {
        var chave = new byte[65];
        chave[0] = 4;
        return new InscricaoPush(endpoint, Base64.getUrlEncoder().withoutPadding().encodeToString(chave),
                Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]));
    }

    private ContaAutenticada conta(RoleEnum papel) {
        var u = new User(null, "avisos-" + UUID.randomUUID(), "teste", papel);
        em.persist(u);
        em.flush();
        return Contas.de(u);
    }

    private Aluno aluno(int ordem, String nome) {
        long login = base + ordem;
        var u = new User(null, String.valueOf(login), "teste", RoleEnum.STUDENT);
        em.persist(u);
        var s = new Student(null, login, nome, null, null, 1, 0);
        s.vincular(u.getId());
        em.persist(s);
        em.flush();
        return new Aluno(Contas.de(u), new Destinatario.Aluno(s.getId()));
    }
}
