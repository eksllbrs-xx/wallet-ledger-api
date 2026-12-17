package io.github.eksllbrsxx.ledger.wallet;

import io.github.eksllbrsxx.ledger.auth.CurrentUser;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/wallets")
class WalletController {

    private final WalletService wallets;

    WalletController(WalletService wallets) {
        this.wallets = wallets;
    }

    @PostMapping
    ResponseEntity<WalletDtos.WalletResponse> open(@Valid @RequestBody WalletDtos.OpenWalletRequest request, Authentication auth) {
        var wallet = wallets.open(CurrentUser.from(auth).id(), request.name());
        return ResponseEntity.created(URI.create("/api/wallets/" + wallet.getId())).body(WalletDtos.WalletResponse.from(wallet));
    }

    /** The caller's own wallets. Admins use {@code GET /api/admin/wallets} to see everyone's. */
    @GetMapping
    List<WalletDtos.WalletResponse> listOwn(Authentication auth) {
        return wallets.listOwn(CurrentUser.from(auth).id()).stream().map(WalletDtos.WalletResponse::from).toList();
    }

    @GetMapping("/{id}")
    WalletDtos.WalletResponse get(@PathVariable UUID id, Authentication auth) {
        return WalletDtos.WalletResponse.from(wallets.get(id, CurrentUser.from(auth)));
    }

    @GetMapping("/{id}/status-changes")
    List<WalletDtos.StatusChangeResponse> statusChanges(@PathVariable UUID id, Authentication auth) {
        return wallets.statusHistory(id, CurrentUser.from(auth)).stream().map(WalletDtos.StatusChangeResponse::from).toList();
    }
}
