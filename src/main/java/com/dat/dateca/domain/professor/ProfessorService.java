package com.dat.dateca.domain.professor;

import com.dat.dateca.domain.Pagina;
import com.dat.dateca.identidade.contracts.CadastroDeContas;


import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class ProfessorService {

    @Autowired
    ProfessorRepository professorRepository;

    @Autowired
    private CadastroDeContas contas;

    @org.springframework.transaction.annotation.Transactional
    public ProfessorDTO createProfessor(ProfessorCreate professorCreate) {
        var professor = new Professor(professorCreate);
        professorRepository.save(professor);

        professor.vincular(contas.convidarProfessor(professorCreate.registrationNumber().toString(), professor.getEmail()));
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
            contas.invalidarConvitePendente(professor.getUsuarioId());
        }
        professor.updateProfessor(professorUpdate);
        professorRepository.save(professor);
        return new ProfessorDTO(professor);
    }

    public Long getProfessorData() {
        return professorRepository.count();
    }

    public ProfessorDTO getProfile(long contaId) {
        var professorOptional = professorRepository.findByUsuarioId(contaId);

        if (professorOptional == null) throw new EntityNotFoundException("Perfil sem vínculo acadêmico.");
        return new ProfessorDTO(professorOptional);
    }

    @org.springframework.transaction.annotation.Transactional
    public void updatePassword(long contaId, String newPassword) {
        contas.trocarSenha(contaId, newPassword);
    }
}
