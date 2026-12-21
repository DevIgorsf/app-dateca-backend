package com.dat.dateca.domain.friendship;

import com.dat.dateca.academico.contracts.PerfilAluno;
import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class FriendshipService {

    @Autowired
    private FriendshipRepository friendshipRepository;

    @Autowired
    private PerfisDeAlunos perfis;

    @Transactional
    public FriendshipResponseDTO sendRequest(UUID requester, UUID receiverId) {
        if (requester.equals(receiverId)) {
            throw new CannotFriendYourselfException();
        }

        perfis.perfil(receiverId)
                .orElseThrow(() -> new EntityNotFoundException("Usuário não encontrado: " + receiverId));

        Friendship friendship = friendshipRepository.findBetween(requester, receiverId).orElse(null);

        if (friendship == null) {
            friendship = new Friendship(requester, receiverId);
        } else {
            switch (friendship.getStatus()) {
                case PENDING -> throw new DuplicateFriendshipException("Já existe uma solicitação pendente entre esses usuários");
                case ACCEPTED -> throw new DuplicateFriendshipException("Vocês já são amigos");
                case BLOCKED -> throw new BlockedUserException();
                case DECLINED, CANCELLED, REMOVED -> friendship.resendFrom(requester, receiverId);
            }
        }

        friendshipRepository.save(friendship);
        return toResponseDTO(friendship);
    }

    @Transactional
    public FriendshipResponseDTO accept(UUID current, UUID friendshipId) {
        Friendship friendship = getOwned(friendshipId, current);
        if (!friendship.getReceiverId().equals(current)) {
            throw new ForbiddenFriendshipActionException("Somente quem recebeu a solicitação pode aceitá-la");
        }
        requireStatus(friendship, FriendshipStatus.PENDING);
        friendship.accept();
        friendshipRepository.save(friendship);
        return toResponseDTO(friendship);
    }

    @Transactional
    public FriendshipResponseDTO decline(UUID current, UUID friendshipId) {
        Friendship friendship = getOwned(friendshipId, current);
        if (!friendship.getReceiverId().equals(current)) {
            throw new ForbiddenFriendshipActionException("Somente quem recebeu a solicitação pode recusá-la");
        }
        requireStatus(friendship, FriendshipStatus.PENDING);
        friendship.decline();
        friendshipRepository.save(friendship);
        return toResponseDTO(friendship);
    }

    @Transactional
    public FriendshipResponseDTO cancel(UUID current, UUID friendshipId) {
        Friendship friendship = getOwned(friendshipId, current);
        if (!friendship.getRequesterId().equals(current)) {
            throw new ForbiddenFriendshipActionException("Somente quem enviou a solicitação pode cancelá-la");
        }
        requireStatus(friendship, FriendshipStatus.PENDING);
        friendship.cancel();
        friendshipRepository.save(friendship);
        return toResponseDTO(friendship);
    }

    @Transactional
    public void remove(UUID current, UUID friendshipId) {
        Friendship friendship = getOwned(friendshipId, current);
        requireStatus(friendship, FriendshipStatus.ACCEPTED);
        friendship.remove();
        friendshipRepository.save(friendship);
    }

    @Transactional
    public FriendshipResponseDTO block(UUID current, UUID friendshipId) {
        Friendship friendship = getOwned(friendshipId, current);
        if (friendship.getStatus() == FriendshipStatus.BLOCKED) {
            throw new IllegalFriendshipStateException("Este usuário já está bloqueado");
        }
        friendship.block(current);
        friendshipRepository.save(friendship);
        return toResponseDTO(friendship);
    }

    @Transactional
    public FriendshipResponseDTO unblock(UUID current, UUID friendshipId) {
        Friendship friendship = getOwned(friendshipId, current);
        requireStatus(friendship, FriendshipStatus.BLOCKED);
        if (!current.equals(friendship.getBlockedBy())) {
            throw new ForbiddenFriendshipActionException("Somente quem bloqueou pode desbloquear");
        }
        friendship.unblock();
        friendshipRepository.save(friendship);
        return toResponseDTO(friendship);
    }

    public Page<FriendshipResponseDTO> listReceived(UUID current, Pageable pageable) {
        Page<Friendship> page = friendshipRepository.findAllByReceiverIdAndStatus(current, FriendshipStatus.PENDING, pageable);
        return enrich(page);
    }

    public Page<FriendshipResponseDTO> listSent(UUID current, Pageable pageable) {
        Page<Friendship> page = friendshipRepository.findAllByRequesterIdAndStatus(current, FriendshipStatus.PENDING, pageable);
        return enrich(page);
    }

    public Page<FriendDTO> listFriends(UUID current, Pageable pageable) {
        Page<Friendship> page = friendshipRepository.findAllByStatusInvolving(FriendshipStatus.ACCEPTED, current, pageable);
        Set<UUID> counterpartIds = page.getContent().stream()
                .map(f -> f.counterpartOf(current))
                .collect(Collectors.toSet());
        Map<UUID, PerfilAluno> students = perfis.perfis(counterpartIds).stream()
                .collect(Collectors.toMap(PerfilAluno::id, s -> s));
        return page.map(f -> new FriendDTO(students.get(f.counterpartOf(current)), f.getAcceptedAt()));
    }

    public long countFriends(UUID current) {
        return friendshipRepository.countByStatusInvolving(FriendshipStatus.ACCEPTED, current);
    }

    public Page<UserSearchDTO> searchUsers(UUID current, String query, Pageable pageable) {
        var ordem = pageable.getSort().stream().map(o -> new PerfisDeAlunos.Ordem(o.getProperty(), o.isAscending())).toList();
        var encontrados = perfis.buscar(query, pageable.getPageNumber(), pageable.getPageSize(), ordem);
        Page<PerfilAluno> page = new PageImpl<>(encontrados.alunos(), pageable, encontrados.total());
        List<UUID> ids = page.getContent().stream().map(PerfilAluno::id).collect(Collectors.toList());

        Map<UUID, RelationshipStatus> relationshipStatuses = new HashMap<>();
        Map<UUID, Long> friendCounts = new HashMap<>();
        if (!ids.isEmpty()) {
            friendshipRepository.findRelevantBetween(current, ids)
                    .forEach(f -> relationshipStatuses.put(f.counterpartOf(current), resolveStatus(f, current)));

            friendshipRepository.countGroupedByRequester(FriendshipStatus.ACCEPTED, ids)
                    .forEach(ic -> friendCounts.merge(ic.getId(), ic.getCount(), Long::sum));
            friendshipRepository.countGroupedByReceiver(FriendshipStatus.ACCEPTED, ids)
                    .forEach(ic -> friendCounts.merge(ic.getId(), ic.getCount(), Long::sum));
        }

        return page.map(student -> {
            RelationshipStatus status = student.id().equals(current)
                    ? RelationshipStatus.SELF
                    : relationshipStatuses.getOrDefault(student.id(), RelationshipStatus.NONE);
            long friendsCount = friendCounts.getOrDefault(student.id(), 0L);
            return new UserSearchDTO(student, friendsCount, status);
        });
    }

    private RelationshipStatus resolveStatus(Friendship friendship, UUID currentId) {
        return switch (friendship.getStatus()) {
            case ACCEPTED -> RelationshipStatus.FRIEND;
            case BLOCKED -> RelationshipStatus.BLOCKED;
            case PENDING -> friendship.getRequesterId().equals(currentId)
                    ? RelationshipStatus.PENDING_SENT
                    : RelationshipStatus.PENDING_RECEIVED;
            case DECLINED, CANCELLED, REMOVED -> RelationshipStatus.NONE;
        };
    }

    private Friendship getOwned(UUID friendshipId, UUID currentId) {
        Friendship friendship = friendshipRepository.findById(friendshipId)
                .orElseThrow(() -> new FriendshipNotFoundException(friendshipId));
        if (!friendship.involves(currentId)) {
            throw new ForbiddenFriendshipActionException("Você não participa desta amizade");
        }
        return friendship;
    }

    private void requireStatus(Friendship friendship, FriendshipStatus expected) {
        if (friendship.getStatus() != expected) {
            throw new IllegalFriendshipStateException("Ação inválida para o status atual: " + friendship.getStatus());
        }
    }

    private FriendshipResponseDTO toResponseDTO(Friendship friendship) {
        var nomes = perfis.nomes(List.of(friendship.getRequesterId(), friendship.getReceiverId()));
        return toResponseDTO(friendship, nomes);
    }

    private static FriendshipResponseDTO toResponseDTO(Friendship friendship, Map<UUID, String> nomes) {
        return new FriendshipResponseDTO(friendship, nomes.get(friendship.getRequesterId()),
                nomes.get(friendship.getReceiverId()));
    }

    private Page<FriendshipResponseDTO> enrich(Page<Friendship> page) {
        Set<UUID> ids = new HashSet<>();
        page.getContent().forEach(f -> {
            ids.add(f.getRequesterId());
            ids.add(f.getReceiverId());
        });
        var nomes = perfis.nomes(ids);
        return page.map(f -> toResponseDTO(f, nomes));
    }
}
