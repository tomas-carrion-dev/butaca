package com.butaca.core.booking.infrastructure.http;

import com.butaca.shared.BuyerId;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Only the contract. S1-11 implements it. */
@RestController
class AllowanceController {

    @GetMapping("/api/v1/shows/{showId}/allowance")
    AllowanceDetails getAllowance(BuyerId buyer, @PathVariable UUID showId) {
        throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED);
    }
}
