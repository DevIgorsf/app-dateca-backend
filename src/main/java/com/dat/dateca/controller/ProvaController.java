package com.dat.dateca.controller;

import com.dat.dateca.domain.prova.ProvaAdminDetalheDTO;
import com.dat.dateca.domain.prova.ProvaAdminResumoDTO;
import com.dat.dateca.domain.prova.ProvaAlunoDTO;
import com.dat.dateca.domain.prova.ProvaCapaDTO;
import com.dat.dateca.domain.prova.ProvaDetalheDTO;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaRankingDTO;
import com.dat.dateca.domain.prova.ProvaRascunhoForm;
import com.dat.dateca.domain.prova.ProvaRelatorioDTO;
import com.dat.dateca.domain.prova.ProvaResponderForm;
import com.dat.dateca.domain.prova.ProvaResultadoDTO;
import com.dat.dateca.domain.prova.ProvaResumoDTO;
import com.dat.dateca.domain.prova.MontagemProvaService;
import com.dat.dateca.domain.prova.ProvaService;
import com.dat.dateca.domain.prova.ProvaTentativaDTO;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.user.User;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.dat.dateca.domain.student.StudentService;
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
    private StudentService studentService;

    @Autowired
    private MontagemProvaService montagem;

    @PostMapping("/montar")
    public ResponseEntity<MontagemProvaService.Publicada> montar(@Valid @RequestBody MontagemProvaService.Pedido pedido,
                                                                 @AuthenticationPrincipal User usuario) {
        return ResponseEntity.status(HttpStatus.CREATED).body(montagem.publicar(pedido, usuario));
    }

    @GetMapping("/minhas")
    public ResponseEntity<List<ProvaResumoDTO>> listarMinhas() {
        Student current = studentService.getAuthenticatedStudent();
        return ResponseEntity.ok(provaService.listarMinhas(current));
    }

    @GetMapping("/publicas")
    public ResponseEntity<List<ProvaResumoDTO>> listarPublicas() {
        Student current = studentService.getAuthenticatedStudent();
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
    public ResponseEntity<ProvaAlunoDTO> impressao(@PathVariable UUID id, @AuthenticationPrincipal User usuario) {
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(provaService.impressao(id, usuario));
    }

    @GetMapping("/admin/{id}/relatorio")
    public ResponseEntity<ProvaRelatorioDTO> relatorioAdmin(@PathVariable UUID id, @AuthenticationPrincipal User usuario) {
        return ResponseEntity.ok(provaService.relatorio(id, usuario));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProvaDetalheDTO> buscarDetalhe(@PathVariable UUID id) {
        Student current = studentService.getAuthenticatedStudent();
        return ResponseEntity.ok(provaService.buscarDetalhe(id, current));
    }

    @PostMapping
    public ResponseEntity<ProvaDetalheDTO> criar(@RequestBody @Valid ProvaForm form) {
        Student current = studentService.getAuthenticatedStudent();
        return ResponseEntity.status(HttpStatus.CREATED).body(provaService.criar(form, current));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProvaDetalheDTO> atualizar(@PathVariable UUID id, @RequestBody @Valid ProvaForm form) {
        Student current = studentService.getAuthenticatedStudent();
        return ResponseEntity.ok(provaService.atualizar(id, form, current));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable UUID id) {
        Student current = studentService.getAuthenticatedStudent();
        provaService.excluir(id, current);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/publicar")
    public ResponseEntity<ProvaDetalheDTO> publicar(@PathVariable UUID id) {
        Student current = studentService.getAuthenticatedStudent();
        return ResponseEntity.ok(provaService.publicar(id, current));
    }

    @PostMapping("/{id}/capa")
    public ResponseEntity<ProvaCapaDTO> salvarCapa(@PathVariable UUID id, @RequestParam("file") MultipartFile file) {
        Student current = studentService.getAuthenticatedStudent();
        try {
            return ResponseEntity.ok(provaService.salvarCapa(id, file, current));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @GetMapping("/{id}/questoes/aluno")
    public ResponseEntity<ProvaAlunoDTO> buscarParaAluno(@PathVariable UUID id) {
        Student current = studentService.getAuthenticatedStudent();
        return ResponseEntity.ok(provaService.buscarParaAluno(id, current));
    }

    /** Começa a contar o tempo de uma prova com duração. Idempotente. */
    @PostMapping("/{id}/iniciar")
    public ResponseEntity<ProvaAlunoDTO> iniciar(@PathVariable UUID id) {
        Student current = studentService.getAuthenticatedStudent();
        return ResponseEntity.ok(provaService.iniciar(id, current));
    }

    @PutMapping("/{id}/tentativa/respostas")
    public ResponseEntity<ProvaTentativaDTO> salvarRascunho(@PathVariable UUID id,
                                                            @RequestBody @Valid ProvaRascunhoForm form) {
        Student current = studentService.getAuthenticatedStudent();
        return ResponseEntity.ok(provaService.salvarRascunho(id, form, current));
    }

    @GetMapping("/{id}/resultado")
    public ResponseEntity<ProvaResultadoDTO> resultado(@PathVariable UUID id) {
        Student current = studentService.getAuthenticatedStudent();
        return ResponseEntity.ok(provaService.resultado(id, current));
    }

    @PostMapping("/{id}/responder")
    public ResponseEntity<ProvaResultadoDTO> responder(@PathVariable UUID id, @RequestBody @Valid ProvaResponderForm form) {
        Student current = studentService.getAuthenticatedStudent();
        return ResponseEntity.ok(provaService.responder(id, form, current));
    }

    @GetMapping("/{id}/ranking")
    public ResponseEntity<List<ProvaRankingDTO>> ranking(@PathVariable UUID id) {
        Student current = studentService.getAuthenticatedStudent();
        return ResponseEntity.ok(provaService.ranking(id, current));
    }
}
