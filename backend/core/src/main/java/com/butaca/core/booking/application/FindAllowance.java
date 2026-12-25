package com.butaca.core.booking.application;

import com.butaca.core.booking.application.BuyerAllowances.Allowance;
import com.butaca.shared.BuyerId;
import com.butaca.shared.ShowId;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Says how many tickets of a show a buyer can still get. */
@Service
public class FindAllowance {

    private final BuyerAllowances allowances;

    FindAllowance(BuyerAllowances allowances) {
        this.allowances = allowances;
    }

    /** Empty if the show is unknown. */
    public Optional<Allowance> find(BuyerId buyer, ShowId show) {
        return allowances.find(buyer, show);
    }
}
