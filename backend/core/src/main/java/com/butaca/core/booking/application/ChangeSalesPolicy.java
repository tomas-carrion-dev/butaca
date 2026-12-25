package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.SalesPolicy;
import com.butaca.shared.ShowId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Applies new selling rules to the next holds. The earlier ones stay as they are. */
@Service
public class ChangeSalesPolicy {

    private final SalesPolicies policies;

    ChangeSalesPolicy(SalesPolicies policies) {
        this.policies = policies;
    }

    @Transactional
    public void change(ShowId show, SalesPolicy policy) {
        policies.save(show, policy);
    }
}
