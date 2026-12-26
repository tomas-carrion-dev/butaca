package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.application.FindAllowance;
import com.butaca.shared.BuyerId;
import com.butaca.shared.ShowId;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class AllowanceController {

    private final FindAllowance findAllowance;

    AllowanceController(FindAllowance findAllowance) {
        this.findAllowance = findAllowance;
    }

    @GetMapping("/api/v1/shows/{showId}/allowance")
    AllowanceDetails getAllowance(BuyerId buyer, @PathVariable UUID showId) {
        return findAllowance
                .find(buyer, new ShowId(showId))
                .map(allowance -> new AllowanceDetails(allowance.maxTicketsPerBuyer(), allowance.remaining()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
