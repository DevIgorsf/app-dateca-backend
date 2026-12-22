package com.dat.dateca.controller;

import com.dat.dateca.domain.prova.ProvaAdminDetalheDTO;
import com.dat.dateca.domain.prova.ProvaAdminResumoDTO;
import com.dat.dateca.domain.prova.ProvaAlunoDTO;
import com.dat.dateca.domain.prova.ProvaCapaDTO;
import com.dat.dateca.domain.prova.ProvaDetalheDTO;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaRankingDTO;
import com.dat.dateca.domain.prova.ProvaRelatorioDTO;
import com.dat.dateca.domain.prova.ProvaResumoDTO;
import com.dat.dateca.domain.prova.MontagemProvaService;
import com.dat.dateca.avaliacoes.application.DenunciasDeProvas;
import com.dat.dateca.domain.simulado.BancoParaProvaDTO;
import com.dat.dateca.domain.simulado.FiltroSimulado;
import com.dat.dateca.domain.simulado.SimuladoService;
import org.springframework.web.bind.annotation.ModelAttribute;
import com.dat.dateca.domain.prova.ProvaService;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/prova")
public class ProvaController {

    @Autowired
    private ProvaService provaService;

    @Autowired
    private AlunosDaConta alunos;

    @Autowired
    private MontagemProvaService montagem;

    @Autowired
    private SimuladoService simulados;

    @Autowired
    private DenunciasDeProvas denuncias;

    /** Questões do banco oficial para o aluno montar a prova dele, sem o gabarito. */
    @GetMapping("/banco")
    public BancoParaProvaDTO banco(ContaAutenticada conta, @ModelAttribute FiltroSimulado filtro,
                                   @RequestParam(defaultValue = "") String texto,
                                   @RequestParam(defaultValue = "0") int pagina) {
        return simulados.bancoParaProva(alunos.idDoAluno(conta), filtro, texto, pagina);
    }

    @PostMapping("/{id}/denuncia")
    public ResponseEntity<Void> denunciar(ContaAutenticada conta, @PathVariable UUID id,
                                          @Valid @RequestBody DenunciasDeProvas.Pedido pedido) {
        denuncias.denunciar(id, pedido, alunos.idDoAluno(conta));
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @GetMapping("/admin/denuncias")
    public DenunciasDeProvas.Fila denuncias() {
        return denuncias.listar();
    }

    @PostMapping("/admin/{id}/retirar")
    public ResponseEntity<Void> retirar(@PathVariable UUID id, @Valid @RequestBody DenunciasDeProvas.Retirada retirada,
                                        ContaAutenticada admin) {
        denuncias.retirar(id, retirada, admin);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/admin/{id}/restaurar")
    public ResponseEntity<Void> restaurar(@PathVariable UUID id) {
        denuncias.restaurar(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/admin/{id}/denuncias/arquivar")
    public ResponseEntity<Void> arquivar(@PathVariable UUID id, ContaAutenticada admin) {
        denuncias.arquivar(id, admin);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/montar")
    public ResponseEntity<MontagemProvaService.Publicada> montar(@Valid @RequestBody MontagemProvaService.Pedido pedido,
                                                                 ContaAutenticada usuario) {
        return ResponseEntity.status(HttpStatus.CREATED).body(montagem.publicar(pedido, usuario));
    }

    @GetMapping("/minhas")
    public ResponseEntity<List<ProvaResumoDTO>> listarMinhas(ContaAutenticada conta) {
        UUID current = alunos.idDoAluno(conta);
        return ResponseEntity.ok(provaService.listarMinhas(current));
    }

    @GetMapping("/publicas")
    public ResponseEntity<List<ProvaResumoDTO>> listarPublicas(ContaAutenticada conta) {
        UUID current = alunos.idDoAluno(conta);
        return ResponseEntity.ok(provaService.listarPublicas(current));
    }

    @GetMapping("/admin")
    public ResponseEntity<List<ProvaAdminResumoDTO>> listarTodas() {
        return ResponseEntity.ok(provaService.listarTodas());
    }

    @GetMapping("/admin/{id}")
    public ResponseEntity<ProvaAdminDetalheDTO> buscarDetalheAdmin(@PathVariable UUID id) {
        return ResponseEntity.ok(provaService.buscarDetalheAdmin(id));
    }

    @GetMapping("/admin/{id}/ranking")
    public ResponseEntity<List<ProvaRankingDTO>> rankingAdmin(@PathVariable UUID id) {
        return ResponseEntity.ok(provaService.rankingAdmin(id));
    }

    @GetMapping("/admin/{id}/impressao")
    public ResponseEntity<ProvaAlunoDTO> impressao(@PathVariable UUID id, ContaAutenticada usuario) {
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(provaService.impressao(id, usuario));
    }

    @GetMapping("/admin/{id}/relatorio")
    public ResponseEntity<ProvaRelatorioDTO> relatorioAdmin(@PathVariable UUID id, ContaAutenticada usuario) {
        return ResponseEntity.ok(provaService.relatorio(id, usuario));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProvaDetalheDTO> buscarDetalhe(ContaAutenticada conta, @PathVariable UUID id) {
        UUID current = alunos.idDoAluno(conta);
        return ResponseEntity.ok(provaService.buscarDetalhe(id, current));
    }

    @PostMapping
    public ResponseEntity<ProvaDetalheDTO> criar(ContaAutenticada conta, @RequestBody @Valid ProvaForm form) {
        UUID current = alunos.idDoAluno(conta);
        return ResponseEntity.status(HttpStatus.CREATED).body(provaService.criar(form, current));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProvaDetalheDTO> atualizar(ContaAutenticada conta, @PathVariable UUID id, @RequestBody @Valid ProvaForm form) {
        UUID current = alunos.idDoAluno(conta);
        return ResponseEntity.ok(provaService.atualizar(id, form, current));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(ContaAutenticada conta, @PathVariable UUID id) {
        UUID current = alunos.idDoAluno(conta);
        provaService.excluir(id, current);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/publicar")
    public ResponseEntity<ProvaDetalheDTO> publicar(ContaAutenticada conta, @PathVariable UUID id) {
        UUID current = alunos.idDoAluno(conta);
        return ResponseEntity.ok(provaService.publicar(id, current));
    }

    @PostMapping("/{id}/capa")
    public ResponseEntity<ProvaCapaDTO> salvarCapa(ContaAutenticada conta, @PathVariable UUID id, @RequestParam("file") MultipartFile file) {
        UUID current = alunos.idDoAluno(conta);
        try {
            return ResponseEntity.ok(provaService.salvarCapa(id, file, current));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @GetMapping("/{id}/ranking")
    public ResponseEntity<List<ProvaRankingDTO>> ranking(ContaAutenticada conta, @PathVariable UUID id) {
        UUID current = alunos.idDoAluno(conta);
        return ResponseEntity.ok(provaService.ranking(id, current));
    }
}
