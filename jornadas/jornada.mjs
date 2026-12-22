// Jornada crítica com os dois aplicativos e a API reais. Veja docs/arquitetura/testes.md.
import assert from 'node:assert/strict';
import { once } from 'node:events';
import fs from 'node:fs';
import http from 'node:http';
import path from 'node:path';
import { chromium } from 'playwright-core';

const API = process.env.API_URL ?? 'http://localhost:8080';
const { PAINEL_DIST, ALUNO_DIST } = process.env;
const SENHA = 'senha-da-jornada';
// Queda simulada e o 409 que leva ao resultado quando a prova já foi entregue.
const ESPERADOS = /ERR_INTERNET_DISCONNECTED|status of 409/;

async function servir(pasta) {
  assert(pasta && fs.existsSync(path.join(pasta, 'index.html')), `Build não encontrado em ${pasta}`);
  const tipos = { '.js': 'text/javascript', '.css': 'text/css', '.html': 'text/html', '.svg': 'image/svg+xml' };
  const servidor = http.createServer((req, res) => {
    let arquivo = path.join(pasta, path.normalize(new URL(req.url, 'http://x').pathname));
    if (!fs.existsSync(arquivo) || fs.statSync(arquivo).isDirectory()) arquivo = path.join(pasta, 'index.html');
    const tipo = path.extname(arquivo);
    res.setHeader('Content-Type', tipos[tipo] ?? 'application/octet-stream');
    // Os builds de desenvolvimento apontam para a porta 8080. API_URL permite usar outra na máquina local.
    if (tipo === '.js') res.end(fs.readFileSync(arquivo, 'utf8').replaceAll('http://localhost:8080', API));
    else fs.createReadStream(arquivo).pipe(res);
  }).listen(0, '127.0.0.1');
  await once(servidor, 'listening');
  return servidor;
}

async function api(metodo, rota, { token, corpo } = {}) {
  const resposta = await fetch(API + rota, {
    method: metodo,
    headers: { 'Content-Type': 'application/json', ...(token && { Authorization: 'Bearer ' + token }) },
    body: corpo && JSON.stringify(corpo),
  });
  const texto = await resposta.text();
  return { status: resposta.status, dados: texto.startsWith('{') || texto.startsWith('[') ? JSON.parse(texto) : texto };
}
// O CI aumenta o limite de logins por IP (DATECA_LIMITE_LOGIN). Mesmo assim, um só por conta pela API.
const tokens = new Map();
async function entrar(login) {
  if (!tokens.has(login)) {
    const r = await api('POST', '/login', { corpo: { login, password: SENHA } });
    assert.equal(r.status, 200, `login de ${login}: ${r.status}`);
    tokens.set(login, r.dados.token);
  }
  return tokens.get(login);
}

const servidores = [await servir(PAINEL_DIST), await servir(ALUNO_DIST)];
const [PAINEL, ALUNO] = servidores.map(s => 'http://127.0.0.1:' + s.address().port);
const navegador = await chromium.launch(process.env.CHROME_BIN ? { executablePath: process.env.CHROME_BIN } : { channel: 'chrome' });
const erros = [];

async function abrir(nome, base, login) {
  const contexto = await navegador.newContext({ locale: 'pt-BR' });
  contexto.setDefaultTimeout(15_000);
  const tela = await contexto.newPage();
  tela.on('pageerror', e => erros.push(`${nome}: ${e.message}`));
  tela.on('console', m => m.type() === 'error' && !ESPERADOS.test(m.text()) && erros.push(`${nome}: ${m.text()}`));
  await tela.goto(base + '/login');
  await tela.locator('#login').fill(login);
  await tela.locator('#password').fill(SENHA);
  await tela.getByRole('button', { name: 'Entrar', exact: true }).click();
  await tela.waitForURL('**/dashboard');
  return tela;
}
let atual;
async function passo(nome, acao) {
  atual = nome;
  await acao();
  console.log('ok  ' + nome);
}

/** O pedido enviado ao fechar a página termina depois dela. */
async function esperar(confere) {
  for (let tentativa = 1; ; tentativa++) {
    try { return await confere(); } catch (erro) { if (tentativa === 20) throw erro; }
    await new Promise(r => setTimeout(r, 250));
  }
}

let docente, aluna, convite, rota;
const TURMA = 'Turma da Jornada', PROVA = 'Prova da Jornada';
const marcar = (enunciado, texto) => aluna.locator('app-questao-alternativas').filter({ hasText: enunciado })
  .locator('label', { hasText: texto }).click();

try {
  await passo('cadastro de alunos e questões pela API', async () => {
    for (const [matricula, nome] of [[900000002, 'Aluna da Turma'], [900000003, 'Aluno de Fora']]) {
      const r = await api('POST', '/aluno/cadastrar', { corpo: { registrationNumber: matricula, name: nome,
        phone: '11999990000', email: matricula + '@jornada.test', password: SENHA } });
      assert.equal(r.status, 201, JSON.stringify(r.dados));
    }
    const token = await entrar('900000001');
    const materia = (await api('GET', '/materia', { token })).dados.content[0].id;
    for (const [statement, certa, errada] of [['Quanto é 2 + 2?', 'quatro', 'cinco'], ['Quanto é 3 + 3?', 'seis', 'sete']]) {
      const r = await api('POST', '/questao', { token, corpo: { statement, pointsEnum: 'Fácil', course: materia,
        correctAnswer: 'A', alternativeA: certa, alternativeB: errada, alternativeC: 'dez', alternativeD: 'onze', alternativeE: 'doze' } });
      assert.equal(r.status, 201, JSON.stringify(r.dados));
    }
  });

  await passo('administrador abre Contas e suporte', async () => {
    const admin = await abrir('admin', PAINEL, 'admin@jornada.test');
    await admin.goto(PAINEL + '/admin/contas');
    await admin.locator('.linha').first().waitFor();
    await admin.context().close();
  });

  await passo('professor não abre Contas, cria a turma e gera o convite', async () => {
    docente = await abrir('docente', PAINEL, '900000001');
    await docente.goto(PAINEL + '/admin/contas');
    await docente.waitForURL('**/admin/dashboard');
    await docente.goto(PAINEL + '/admin/turmas');
    await docente.getByRole('button', { name: 'Nova turma' }).click();
    await docente.getByLabel('Nome da turma').fill(TURMA);
    await docente.getByRole('dialog').getByLabel('Disciplina').fill('Redes');
    await docente.getByLabel('Período').fill('2026.2');
    await docente.getByRole('button', { name: 'Criar turma' }).click();
    await docente.getByLabel('Validade do novo convite').fill(new Date(Date.now() + 5 * 86_400_000).toISOString().slice(0, 10));
    await docente.getByRole('button', { name: 'Gerar convite' }).click();
    convite = await docente.getByLabel('Código do convite').inputValue();
    assert.match(convite, /^[0-9a-f-]{36}$/);
  });

  await passo('aluna entra na turma com o convite', async () => {
    aluna = await abrir('aluna', ALUNO, '900000002');
    await aluna.goto(ALUNO + '/client/turmas');
    await aluna.getByLabel('Código do convite').fill(convite);
    await aluna.getByRole('button', { name: 'Entrar na turma' }).click();
    await aluna.getByRole('heading', { name: TURMA }).waitFor();
  });

  await passo('professor monta a prova e publica para a turma', async () => {
    await docente.getByRole('button', { name: 'Atualizar', exact: true }).click();
    await docente.getByRole('link', { name: 'Montar prova para a turma' }).click();
    await docente.getByLabel('Incluir Quanto é 2 + 2?').check();
    await docente.getByLabel('Incluir Quanto é 3 + 3?').check();
    await docente.locator('[name=titulo]').fill(PROVA);
    await docente.locator('[name=disciplina]').fill('Redes');
    await docente.locator('[name=duracao]').fill('30');
    await docente.getByRole('button', { name: 'Publicar prova' }).click();
    await docente.getByText(`Prova “${PROVA}” publicada.`).waitFor();
  });

  await passo('aluna responde, perde a rede, recarrega e continua', async () => {
    await aluna.reload();
    await aluna.getByRole('link', { name: 'Responder' }).click();
    await aluna.getByRole('button', { name: 'Iniciar prova' }).click();
    rota = new URL(aluna.url()).pathname;
    await marcar('2 + 2', 'quatro');
    await aluna.getByText('Respostas salvas').waitFor();
    await aluna.context().setOffline(true);
    await marcar('3 + 3', 'seis');
    await aluna.getByText('Respostas salvas').waitFor({ state: 'detached' });
    await aluna.context().setOffline(false);
    await aluna.getByText('Respostas salvas').waitFor();
    await aluna.reload();
    await aluna.getByText('2 de 2 respondidas').waitFor();
  });

  await passo('fechar a aba logo depois de marcar não perde a resposta', async () => {
    const token = await entrar('900000002');
    const consulta = `/prova/${rota.split('/').at(-1)}/questoes/aluno`;
    // A montagem embaralha as alternativas: compara o texto, não a letra.
    const salvas = async () => {
      const { questoes, tentativa } = (await api('GET', consulta, { token })).dados;
      return tentativa.respostas.map(r => questoes.find(q => q.id === r.provaQuestaoId)['alternative' + r.respostaEscolhida]).sort();
    };
    assert.deepEqual(await salvas(), ['quatro', 'seis']);
    await marcar('3 + 3', 'sete');
    await aluna.close();
    await esperar(async () => assert.deepEqual(await salvas(), ['quatro', 'sete']));
    await aluna.context().close();
    aluna = await abrir('aluna', ALUNO, '900000002');
    await aluna.goto(ALUNO + rota);
    await aluna.getByText('2 de 2 respondidas').waitFor();
    await marcar('3 + 3', 'seis');
    // Sair para outro endereço também é fechar a página.
    await aluna.goto('about:blank');
    await esperar(async () => assert.deepEqual(await salvas(), ['quatro', 'seis']));
    await aluna.goto(ALUNO + rota);
    await aluna.getByText('2 de 2 respondidas').waitFor();
  });

  await passo('aluna envia uma vez e vê o resultado ao reabrir', async () => {
    await aluna.getByRole('button', { name: 'Enviar respostas' }).click();
    await aluna.getByRole('heading', { name: '2 de 2 acertos' }).waitFor();
    await aluna.goto(ALUNO + '/client/turmas');
    await aluna.getByRole('link', { name: 'Ver resultado' }).click();
    await aluna.getByRole('heading', { name: '2 de 2 acertos' }).waitFor();
    await aluna.getByText('Aluna da Turma').first().waitFor();
  });

  await passo('aluna monta simulado com questão nunca respondida, e fechar a aba não perde a resposta', async () => {
    const token = await entrar('900000002');
    const admin = await entrar('admin@jornada.test');
    const chamar = async (metodo, caminho, corpo) => {
      const r = await api(metodo, '/importacao/provas' + caminho, { token: admin, corpo });
      assert.equal(r.status, 200, JSON.stringify(r.dados));
      return r.dados;
    };
    const { importJobId } = await chamar('POST', '/rascunhos?title=Treino');
    await chamar('PUT', `/${importJobId}/rascunho`, { title: 'Treino da Jornada', institution: 'Banca da Jornada', year: 2025, questions: [{ number: 1, statement: 'Quanto é 4 + 4?',
      annulled: false, needsReview: false, correctAlternativeLabel: 'A', alternatives: [{ label: 'A', text: 'oito' }, { label: 'B', text: 'nove' }] }] });
    await chamar('POST', `/${importJobId}/publicar`, { paraAlunos: true });
    const tela = await abrir('simulado', ALUNO, '900000002');
    await tela.goto(ALUNO + '/client/simulados');
    await tela.getByLabel('Banca').selectOption('Banca da Jornada (1)');
    await tela.getByText('1 questão disponível.').waitFor();
    await tela.getByLabel('Situação').selectOption('Não respondidas (1)');
    await tela.getByRole('button', { name: 'Começar simulado' }).click();
    await tela.waitForURL(/simulados\/[0-9a-f-]{36}$/);
    const id = tela.url().split('/').at(-1);
    await tela.getByRole('heading', { name: 'Simulado · Banca da Jornada · Não respondidas' }).waitFor();
    await tela.locator('app-questao-alternativas').filter({ hasText: '4 + 4' }).locator('label', { hasText: 'oito' }).click();
    await tela.close();
    await esperar(async () => {
      const { questoes } = (await api('GET', '/simulado/' + id, { token })).dados;
      assert.deepEqual(questoes.filter(q => q.respostaEscolhida).map(q => q.questao['alternative' + q.respostaEscolhida]), ['oito']);
    });
    await tela.context().close();
  });

  await passo('aluna cria desafio público com o banco, outro aluno responde e denuncia, e o painel retira', async () => {
    const autora = await abrir('desafio', ALUNO, '900000002');
    await autora.goto(ALUNO + '/client/provas/criar/manual');
    await autora.getByLabel('Título *').fill('Desafio da Jornada');
    await autora.getByLabel('Disciplina *').selectOption('Clínica médica');
    await autora.getByRole('button', { name: 'Próximo' }).click();
    await autora.getByRole('button', { name: 'Escolher do banco' }).click();
    await autora.getByLabel('Banca').selectOption('Banca da Jornada (1)');
    await autora.getByText('1 questão encontrada.').waitFor();
    await autora.getByRole('button', { name: 'Adicionar', exact: true }).click();
    await autora.getByText('Questão 1 · do banco').waitFor();
    await autora.getByRole('button', { name: 'Próximo' }).click();
    await autora.getByRole('button', { name: /Desafio público/ }).click();
    await autora.getByLabel('Tempo para responder (minutos)').fill('10');
    const encerramento = new Date(Date.now() + 3 * 86_400_000).toISOString().slice(0, 10);
    await autora.getByLabel('Data de Encerramento').fill(encerramento);
    await autora.getByRole('button', { name: 'Próximo' }).click();
    await autora.getByText('Prova pronta para publicação!').waitFor();
    await autora.getByRole('button', { name: 'Publicar Prova' }).last().click();
    await autora.waitForURL('**/client/provas');
    await autora.context().close();

    const deFora = await entrar('900000003');
    const pontos = async () => (await api('GET', '/aluno/perfil', { token: deFora })).dados.points;
    const antes = await pontos();
    const desafio = (await api('GET', '/prova/publicas', { token: deFora })).dados.find(p => p.titulo === 'Desafio da Jornada');
    assert(desafio?.desafio, 'o desafio aparece para quem não é amigo da autora');
    assert.equal((await api('POST', `/prova/${desafio.id}/iniciar`, { token: await entrar('900000002') })).status, 409);

    const tela = await abrir('participante', ALUNO, '900000003');
    await tela.goto(ALUNO + '/client/provas/responder/' + desafio.id);
    await tela.getByText(/Desafio público criado por um aluno/).waitFor();
    await tela.getByRole('button', { name: 'Iniciar prova' }).click();
    await tela.locator('app-questao-alternativas').filter({ hasText: '4 + 4' }).locator('label', { hasText: 'oito' }).click();
    await tela.getByRole('button', { name: 'Enviar respostas' }).click();
    await tela.getByRole('heading', { name: 'Respostas enviadas' }).waitFor();
    await tela.getByRole('button', { name: 'Denunciar prova' }).click();
    await tela.getByLabel('Motivo').selectOption({ label: 'Propaganda ou spam' });
    await tela.getByRole('button', { name: 'Enviar denúncia' }).click();
    await tela.getByText('Denúncia enviada. A administração vai analisar.').waitFor();
    await tela.context().close();
    assert.equal(await pontos(), antes, 'o desafio não soma pontos no ranking geral');

    const painel = await abrir('denuncias', PAINEL, 'admin@jornada.test');
    await painel.goto(PAINEL + '/admin/denuncias');
    await painel.getByText('1 pendente').waitFor();
    await painel.getByRole('button', { name: 'Retirar prova' }).click();
    await painel.getByLabel('Motivo para o autor').fill('Teste da jornada');
    await painel.getByRole('button', { name: 'Retirar', exact: true }).click();
    await painel.getByText('Desafio da Jornada foi retirada.', { exact: false }).waitFor();
    await painel.context().close();
    const publicas = (await api('GET', '/prova/publicas', { token: deFora })).dados;
    assert(!publicas.some(p => p.id === desafio.id), 'a prova retirada some para os participantes');
  });

  await passo('administração limita o gratuito, libera um plano com prazo e a aluna vê o próprio uso', async () => {
    const painel = await abrir('planos', PAINEL, 'admin@jornada.test');
    await painel.goto(PAINEL + '/admin/planos');
    await painel.getByLabel('Modo de Simulados criados').selectOption('LIMITADO');
    await painel.getByLabel('Limite de Simulados criados').fill('1');
    await painel.getByRole('button', { name: 'Salvar' }).click();
    await painel.getByText('A mudança já vale para as contas.').waitFor();
    await painel.getByRole('button', { name: 'Novo plano' }).click();
    await painel.locator('input[name=novoNome]').fill('Piloto da Jornada');
    await painel.getByRole('button', { name: 'Criar', exact: true }).click();
    await painel.getByText('Plano criado com os benefícios do gratuito.', { exact: false }).waitFor();
    await painel.getByRole('heading', { name: 'Piloto da Jornada' }).waitFor();
    await painel.getByLabel('Modo de Simulados criados').selectOption('LIVRE');
    await painel.getByRole('button', { name: 'Salvar' }).click();
    await painel.getByText('A mudança já vale para as contas.').waitFor();

    await painel.goto(PAINEL + '/admin/contas');
    await painel.getByLabel('Buscar conta').fill('900000002@jornada.test');
    await painel.getByRole('button', { name: 'Buscar' }).click();
    await painel.locator('.linha', { hasText: 'Aluno' }).first().click();
    await painel.getByText('Pelo plano gratuito do público.').first().waitFor();
    await painel.locator('select[name=plano]').selectOption({ label: 'Piloto da Jornada' });
    await painel.locator('input[name=motivo]').fill('Piloto da jornada');
    await painel.getByRole('button', { name: 'Liberar', exact: true }).click();
    await painel.getByText('Pela liberação do plano Piloto da Jornada', { exact: false }).first().waitFor();
    await painel.context().close();

    await aluna.goto(ALUNO + '/client/plano');
    await aluna.getByText('Piloto da Jornada, até', { exact: false }).waitFor();
    await aluna.getByText('Simulados criados').waitFor();
  });

  await passo('administração marca o plano do piloto e acompanha os participantes e a cobertura do banco', async () => {
    const painel = await abrir('piloto', PAINEL, 'admin@jornada.test');
    await painel.goto(PAINEL + '/admin/planos');
    await painel.locator('.linha', { hasText: 'Piloto da Jornada' }).click();
    await painel.getByRole('heading', { name: 'Piloto da Jornada' }).waitFor();
    await painel.locator('input[name=piloto]').check();
    await painel.getByRole('button', { name: 'Salvar' }).click();
    await painel.getByText('A mudança já vale para as contas.').waitFor();
    await painel.locator('.linha', { hasText: 'Piloto da Jornada' }).locator('.selo.piloto').waitFor();

    await painel.goto(PAINEL + '/admin/piloto');
    await painel.getByRole('row').filter({ hasText: 'Piloto da Jornada' }).filter({ hasText: 'Sem resposta' }).waitFor();
    await painel.getByRole('heading', { name: 'Disposição a pagar' }).waitFor();
    await painel.getByRole('textbox', { name: 'Faixa 1' }).waitFor();

    await painel.goto(PAINEL + '/admin/cobertura');
    await painel.getByRole('rowheader', { name: /Clínica médica/ }).waitFor();
    await painel.getByRole('textbox', { name: 'Área 1' }).waitFor();
    await painel.context().close();
  });

  await passo('administração cadastra uma instituição com contrato de vagas e encerra', async () => {
    const painel = await abrir('instituicoes', PAINEL, 'admin@jornada.test');
    await painel.goto(PAINEL + '/admin/instituicoes');
    await painel.getByRole('button', { name: 'Nova instituição' }).click();
    await painel.locator('input[name=novoNome]').fill('Hospital da Jornada');
    await painel.locator('input[name=novoDocumento]').fill('11.222.333/0001-81');
    await painel.getByRole('button', { name: 'Cadastrar' }).click();
    await painel.getByText('Agora cadastre o contrato.').waitFor();
    await painel.getByRole('button', { name: 'Novo contrato' }).click();
    await painel.locator('input[name=vagasAluno]').fill('40');
    await painel.getByRole('button', { name: 'Salvar contrato' }).click();
    await painel.getByText('Contrato cadastrado.').waitFor();
    await painel.locator('.linha', { hasText: 'Hospital da Jornada' }).getByText('40 vagas de aluno', { exact: false }).waitFor();
    await painel.locator('article', { hasText: 'Vigente' }).getByRole('button', { name: 'Encerrar' }).click();
    await painel.locator('textarea[name=motivo]').fill('Fim da jornada');
    await painel.locator('dialog[open]').getByRole('button', { name: 'Encerrar' }).click();
    await painel.getByText('As vagas deixam de valer agora.').waitFor();
    await painel.locator('.linha', { hasText: 'Hospital da Jornada' }).getByText('Sem contrato vigente').waitFor();
    await painel.context().close();
  });

  await passo('professor acompanha a entrega', async () => {
    await docente.getByRole('link', { name: 'Acompanhar entregas' }).click();
    await docente.getByText('1 de 1 entregas').waitFor();
  });

  await passo('aluno de fora da turma e aluno no painel são recusados', async () => {
    const id = rota.split('/').at(-1);
    const token = await entrar('900000003');
    for (const [metodo, caminho] of [['GET', `/prova/${id}/questoes/aluno`], ['POST', `/prova/${id}/iniciar`], ['GET', '/contas'], ['GET', '/turmas']]) {
      assert.equal((await api(metodo, caminho, { token })).status, 403, metodo + ' ' + caminho);
    }
    const dadosDaTurma = (await api('GET', '/turmas/minhas', { token })).dados;
    assert.deepEqual([dadosDaTurma.turmas, dadosDaTurma.provas], [[], []]);
  });

  await passo('a Central de Operação recebe os sinais dos dois aplicativos', async () => {
    const token = await entrar('admin@jornada.test');
    const linhas = async app => (await api('GET', '/operacao?minutos=15&app=' + app, { token })).dados.aplicacoes[0].linhas;
    const comSucesso = lista => lista.filter(l => l.sucessos > 0).map(l => l.nome);
    const doAluno = comSucesso(await linhas('ALUNO')), doPainel = comSucesso(await linhas('PROFESSOR'));
    for (const etapa of ['LOGIN', 'INICIO', 'SALVAMENTO', 'RETOMADA', 'ENVIO', 'RESULTADO']) assert(doAluno.includes(etapa), etapa);
    for (const etapa of ['LOGIN', 'PUBLICACAO']) assert(doPainel.includes(etapa), etapa);
  });

  atual = 'sem erros no console';
  assert.deepEqual(erros, []);
  console.log('Jornada concluída.');
} catch (erro) {
  console.error(`FALHA em "${atual}": ${erro.message}`);
  if (erros.length) console.error('Erros do navegador:\n' + erros.join('\n'));
  fs.mkdirSync('falha', { recursive: true });
  for (const [nome, tela] of Object.entries({ docente, aluna })) {
    await tela?.screenshot({ path: `falha/${nome}.png`, fullPage: true }).catch(() => undefined);
  }
  process.exitCode = 1;
} finally {
  await navegador.close();
  servidores.forEach(s => s.close());
}
