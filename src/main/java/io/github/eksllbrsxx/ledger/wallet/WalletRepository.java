package io.github.eksllbrsxx.ledger.wallet;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletRepository extends JpaRepository<Wallet, UUID> {

    List<Wallet> findByOwnerIdOrderByCreatedAtAscIdAsc(UUID ownerId);

    long countByOwnerId(UUID ownerId);

    Page<Wallet> findByStatus(WalletStatus status, Pageable pageable);

    /** Locks the wallet's row until the transaction ends, so two admins can't change its status at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Wallet w where w.id = :id")
    Optional<Wallet> lockById(@Param("id") UUID id);
}
