package io.github.eksllbrsxx.ledger.wallet;

import io.github.eksllbrsxx.ledger.auth.CurrentUser;
import io.github.eksllbrsxx.ledger.common.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Wallet operations for staff. Every route under {@code /api/admin} requires the ADMIN role (SecurityConfig). */
@RestController
@RequestMapping("/api/admin/wallets")
class AdminWalletController {

    private final WalletService wallets;

    AdminWalletController(WalletService wallets) {
        this.wallets = wallets;
    }

    @GetMapping
    PageResponse<WalletDtos.WalletResponse> list(
            @RequestParam(required = false) WalletStatus status,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize) {
        var request = PageRequest.of(page - 1, pageSize, Sort.by("createdAt", "id"));
        return PageResponse.from(wallets.listAll(status, request), WalletDtos.WalletResponse::from);
    }

    @PostMapping("/{id}/freeze")
    WalletDtos.WalletResponse freeze(@PathVariable UUID id, @Valid @RequestBody WalletDtos.StatusChangeRequest request, Authentication auth) {
        return WalletDtos.WalletResponse.from(wallets.changeStatus(id, WalletStatus.FROZEN, request.reason(), CurrentUser.from(auth)));
    }

    @PostMapping("/{id}/unfreeze")
    WalletDtos.WalletResponse unfreeze(@PathVariable UUID id, @Valid @RequestBody WalletDtos.StatusChangeRequest request, Authentication auth) {
        return WalletDtos.WalletResponse.from(wallets.changeStatus(id, WalletStatus.ACTIVE, request.reason(), CurrentUser.from(auth)));
    }
}
