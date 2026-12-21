package com.dat.dateca.controller;

import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.domain.friendship.FriendDTO;
import com.dat.dateca.domain.friendship.FriendshipRequestDTO;
import com.dat.dateca.domain.friendship.FriendshipResponseDTO;
import com.dat.dateca.domain.friendship.FriendshipService;
import com.dat.dateca.domain.friendship.UserSearchDTO;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class FriendshipController {

    @Autowired
    private FriendshipService friendshipService;

    @Autowired
    private AlunosDaConta alunos;

    private UUID aluno(ContaAutenticada conta) {
        return alunos.alunoDaConta(conta)
                .orElseThrow(() -> new AcessoNegadoException("Apenas alunos têm amizades"));
    }

    @PostMapping("/friendships")
    public ResponseEntity<FriendshipResponseDTO> sendRequest(ContaAutenticada conta, @RequestBody @Valid FriendshipRequestDTO dto) {
        UUID current = aluno(conta);
        return ResponseEntity.status(HttpStatus.CREATED).body(friendshipService.sendRequest(current, dto.receiverId()));
    }

    @PatchMapping("/friendships/{id}/accept")
    public ResponseEntity<FriendshipResponseDTO> accept(ContaAutenticada conta, @PathVariable UUID id) {
        UUID current = aluno(conta);
        return ResponseEntity.ok(friendshipService.accept(current, id));
    }

    @PatchMapping("/friendships/{id}/decline")
    public ResponseEntity<FriendshipResponseDTO> decline(ContaAutenticada conta, @PathVariable UUID id) {
        UUID current = aluno(conta);
        return ResponseEntity.ok(friendshipService.decline(current, id));
    }

    @PatchMapping("/friendships/{id}/cancel")
    public ResponseEntity<FriendshipResponseDTO> cancel(ContaAutenticada conta, @PathVariable UUID id) {
        UUID current = aluno(conta);
        return ResponseEntity.ok(friendshipService.cancel(current, id));
    }

    @DeleteMapping("/friendships/{id}")
    public ResponseEntity<Void> remove(ContaAutenticada conta, @PathVariable UUID id) {
        UUID current = aluno(conta);
        friendshipService.remove(current, id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/friendships/{id}/block")
    public ResponseEntity<FriendshipResponseDTO> block(ContaAutenticada conta, @PathVariable UUID id) {
        UUID current = aluno(conta);
        return ResponseEntity.ok(friendshipService.block(current, id));
    }

    @PatchMapping("/friendships/{id}/unblock")
    public ResponseEntity<FriendshipResponseDTO> unblock(ContaAutenticada conta, @PathVariable UUID id) {
        UUID current = aluno(conta);
        return ResponseEntity.ok(friendshipService.unblock(current, id));
    }

    @GetMapping("/me/friends")
    public ResponseEntity<Page<FriendDTO>> listFriends(ContaAutenticada conta, @PageableDefault(size = 20) Pageable pageable) {
        UUID current = aluno(conta);
        return ResponseEntity.ok(friendshipService.listFriends(current, pageable));
    }

    @GetMapping("/me/friends/count")
    public ResponseEntity<Long> countFriends(ContaAutenticada conta) {
        UUID current = aluno(conta);
        return ResponseEntity.ok(friendshipService.countFriends(current));
    }

    @GetMapping("/me/friendships/received")
    public ResponseEntity<Page<FriendshipResponseDTO>> listReceived(ContaAutenticada conta, @PageableDefault(size = 20) Pageable pageable) {
        UUID current = aluno(conta);
        return ResponseEntity.ok(friendshipService.listReceived(current, pageable));
    }

    @GetMapping("/me/friendships/sent")
    public ResponseEntity<Page<FriendshipResponseDTO>> listSent(ContaAutenticada conta, @PageableDefault(size = 20) Pageable pageable) {
        UUID current = aluno(conta);
        return ResponseEntity.ok(friendshipService.listSent(current, pageable));
    }

    @GetMapping("/users/search")
    public ResponseEntity<Page<UserSearchDTO>> search(ContaAutenticada conta, @RequestParam String q, @PageableDefault(size = 20) Pageable pageable) {
        UUID current = aluno(conta);
        return ResponseEntity.ok(friendshipService.searchUsers(current, q, pageable));
    }
}
