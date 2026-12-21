package com.dat.dateca.controller;

import com.dat.dateca.domain.ranking.RankingResponseDTO;
import com.dat.dateca.domain.ranking.RankingService;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class RankingController {

    @Autowired
    private RankingService rankingService;

    @Autowired
    private AlunosDaConta alunos;

    @GetMapping("/ranking/friends")
    public ResponseEntity<RankingResponseDTO> friendsRanking(ContaAutenticada conta, @PageableDefault(size = 20) Pageable pageable) {
        UUID current = alunos.idDoAluno(conta);
        return ResponseEntity.ok(rankingService.getFriendsRanking(current, pageable));
    }
}
