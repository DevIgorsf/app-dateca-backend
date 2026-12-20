package com.dat.dateca.domain.professor;

import com.dat.dateca.domain.Pagina;


import com.dat.dateca.infra.security.SessionService;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class ProfessorService {

    @Autowired
    ProfessorRepository professorRepository;

    @Autowired
    UserRepository userRepository;

    @Autowired
    private SessionService sessions;

    @org.springframework.transaction.annotation.Transactional
    public ProfessorDTO createProfessor(ProfessorCreate professorCreate) {
        var professor = new Professor(professorCreate);
        professorRepository.save(professor);

        User usuario = new User();
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        usuario.setLogin(professorCreate.registrationNumber().toString());
        usuario.setPassword(encoder.encode(UUID.randomUUID().toString()));
        usuario.setConvitePendente(true);
        usuario.setRoles(RoleEnum.PROFESSOR);
        userRepository.save(usuario);
        professor.vincular(usuario);

        sessions.enviarLink(usuario, professor.getEmail(), true);
        return new ProfessorDTO(professor);
    }

    public List<ProfessorRepository.Opcao> opcoes() {
        return professorRepository.findAllByOrderByNameAscIdAsc();
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public Pagina<ProfessorDTO> listar(int page, int size, String sort) {
        var pedido = Pagina.pedido(page, size, sort, "name", "registrationNumber", "email", "phone");
        var resultado = professorRepository.findAll(pedido);
        return new Pagina<>(resultado.map(ProfessorDTO::new));
    }

    public String deleteProfessor(Long id) {
        Professor professor = professorRepository.getReferenceById(id);
        if (professor.getUsuarioId() != null)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
                    "Perfil vinculado. Use Contas para bloquear o acesso e preservar o histórico.");
        professorRepository.delete(professor);

        return "Excluido com sucesso";
    }

    public ProfessorDTO getProfessor(Long id) {
        var professor = professorRepository.findById(id);
        if(professor.isEmpty()) {
            throw new EntityNotFoundException("Professor não encontrado");
        }
        return new ProfessorDTO(professor.get());
    }

    @org.springframework.transaction.annotation.Transactional
    public ProfessorDTO updateProfessor(Long id, ProfessorUpdate professorUpdate) {
        var professorOptional = professorRepository.findById(id);
        if( professorOptional.isEmpty()) {
            throw new EntityNotFoundException("Professor não encontrado");
        }
        Professor professor =  professorOptional.get();
        if (professor.getUsuarioId() != null && professorUpdate.registrationNumber() != null &&
                !professorUpdate.registrationNumber().equals(professor.getRegistrationNumber()))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
                    "A matrícula está vinculada a uma conta.");
        if (professor.getUsuarioId() != null && professorUpdate.email() != null &&
                !professorUpdate.email().equals(professor.getEmail())) {
            var conta = userRepository.findById(professor.getUsuarioId()).orElseThrow();
            if (conta.isConvitePendente()) conta.revogar();
        }
        professor.updateProfessor(professorUpdate);
        professorRepository.save(professor);
        return new ProfessorDTO(professor);
    }

    public Long getProfessorData() {
        return professorRepository.count();
    }

    public ProfessorDTO getProfile(String registrationNumber) {
        var professorOptional = professorRepository.findByUserLogin(registrationNumber);

        if (professorOptional == null) throw new EntityNotFoundException("Perfil sem vínculo acadêmico.");
        return new ProfessorDTO(professorOptional);
    }

    public void updatePassword(String registrationNumber, String newPassword) {
        User usuario = (User) userRepository.findByLogin(registrationNumber);

        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        usuario.setPassword(encoder.encode(newPassword));
        userRepository.save(usuario);
    }
}
