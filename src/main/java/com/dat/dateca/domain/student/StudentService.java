package com.dat.dateca.domain.student;

import com.dat.dateca.domain.Pagina;
import com.dat.dateca.identidade.contracts.CadastroDeContas;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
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

    public List<StudentWithIndex> rankingStudent(long contaId) {
        List<Student> allStudents = studentRepository.findAllByOrderByPointsDesc();
        Student student = studentRepository.findByUsuarioId(contaId);

        if (student == null) {
            return null;
        }

        int studentIndex = allStudents.indexOf(student);

        if (studentIndex == -1) {
            return null;
        }

        int startIndex = Math.max(0, studentIndex - 2);
        int endIndex = Math.min(allStudents.size() - 1, studentIndex + 2);

        return IntStream.rangeClosed(startIndex, endIndex)
                .mapToObj(index -> new StudentWithIndex(allStudents.get(index), index + 1))
                .collect(Collectors.toList());
    }

    public List<StudentWithIndex> rankingAll() {
        List<Student> allStudents = studentRepository.findAllByOrderByPointsDesc();

        List<StudentWithIndex> responseList = allStudents.stream()
                .map(student -> new StudentWithIndex(student, allStudents.indexOf(student) + 1))
                .collect(Collectors.toList());

        return responseList;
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
