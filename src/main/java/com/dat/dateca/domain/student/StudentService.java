package com.dat.dateca.domain.student;

import com.dat.dateca.domain.Pagina;
import com.dat.dateca.identidade.contracts.CadastroDeContas;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
public class StudentService {

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private CadastroDeContas contas;

    @org.springframework.transaction.annotation.Transactional
    public StudentDTO cadastroAluno(StudentRegistration cadastro) {
        var studentCadastro = cadastro.perfil();
        var student = new Student(studentCadastro);
        studentRepository.save(student);

        student.vincular(contas.criarAluno(studentCadastro.registrationNumber().toString(), cadastro.password()));

        return new StudentDTO(student);
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public Pagina<StudentDTO> listar(int page, int size, String sort) {
        var pedido = Pagina.pedido(page, size, sort, "name", "registrationNumber", "email", "phone", "semester");
        var resultado = studentRepository.findAll(pedido);
        return new Pagina<>(resultado.map(StudentDTO::new));
    }

    /** O aluno e até dois vizinhos de cada lado no ranking geral. */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<StudentWithIndex> rankingStudent(long contaId) {
        Student student = studentRepository.findByUsuarioId(contaId);
        if (student == null) {
            return null;
        }
        UUID atual = student.getId();
        List<Student> ranking = visiveis(atual);
        int indice = IntStream.range(0, ranking.size())
                .filter(i -> ranking.get(i).getId().equals(atual)).findFirst().orElse(-1);
        if (indice == -1) {
            return null;
        }
        int inicio = Math.max(0, indice - 2);
        int fim = Math.min(ranking.size() - 1, indice + 2);
        return IntStream.rangeClosed(inicio, fim)
                .mapToObj(i -> new StudentWithIndex(ranking.get(i), i + 1, ranking.get(i).getId().equals(atual)))
                .collect(Collectors.toList());
    }

    /**
     * Pontos acumulados desde o cadastro. Quem saiu do ranking aparece só para si mesmo.
     *
     * @param contaId a conta do aluno que vê; nula no painel, que também não vê quem saiu
     */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<StudentWithIndex> rankingAll(Long contaId) {
        Student student = contaId == null ? null : studentRepository.findByUsuarioId(contaId);
        UUID atual = student == null ? null : student.getId();
        List<Student> ranking = visiveis(atual);
        return IntStream.range(0, ranking.size())
                .mapToObj(i -> new StudentWithIndex(ranking.get(i), i + 1, ranking.get(i).getId().equals(atual)))
                .collect(Collectors.toList());
    }

    private List<Student> visiveis(UUID atual) {
        return studentRepository.findAllByOrderByPointsDesc().stream()
                .filter(s -> !s.isRankingOculto() || s.getId().equals(atual))
                .toList();
    }

    @org.springframework.transaction.annotation.Transactional
    public void aparecerNoRanking(long contaId, boolean aparecer) {
        getPerfil(contaId).aparecerNoRanking(aparecer);
    }


    public Student getPerfil(long contaId) {
        Student student = studentRepository.findByUsuarioId(contaId);
        if (student == null) throw new jakarta.persistence.EntityNotFoundException("Aluno sem vínculo acadêmico.");
        return student;
    }

    public StudentDTO updatePerfil(long contaId, StudentCadastro studentCadastro) {
        Student student = getPerfil(contaId);

        student.update(studentCadastro);
        studentRepository.save(student);

        return new StudentDTO(student);
    }

    public Long getStudentData() {
        return studentRepository.count();
    }
}
