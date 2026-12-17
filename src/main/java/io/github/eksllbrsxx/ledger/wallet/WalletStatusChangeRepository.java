package io.github.eksllbrsxx.ledger.wallet;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletStatusChangeRepository extends JpaRepository<WalletStatusChange, Long> {

    List<WalletStatusChange> findByWalletIdOrderByIdAsc(UUID walletId);
}
