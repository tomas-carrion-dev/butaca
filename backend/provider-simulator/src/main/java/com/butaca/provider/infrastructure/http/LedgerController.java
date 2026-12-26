package com.butaca.provider.infrastructure.http;

import com.butaca.provider.application.Ledger;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** What really happened with the money of a purchase, for whoever checks the merchant. */
@RestController
@RequestMapping("/v1/ledger")
class LedgerController {

    private final Ledger ledger;

    LedgerController(Ledger ledger) {
        this.ledger = ledger;
    }

    /** @param cursor the last entry of the page before */
    @GetMapping
    LedgerPage getLedger(
            @RequestParam @Pattern(regexp = AuthorizationRequest.PRINTABLE) String reference,
            @RequestParam(defaultValue = "0") @Min(0) long cursor,
            @RequestParam(defaultValue = "100") @Min(1) @Max(100) int limit) {
        return LedgerPage.of(ledger.find(reference, cursor, limit + 1), limit);
    }
}
