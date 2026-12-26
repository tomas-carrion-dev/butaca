package com.butaca.core.booking.infrastructure;

import com.butaca.contracts.catalog.SalesPolicyChanged;
import com.butaca.core.booking.application.ChangeSalesPolicy;
import com.butaca.core.booking.domain.SalesPolicy;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** The version of the policy makes a repeated message harmless, so the id of the message is not saved. */
@Component
class SalesPolicyChangedListener {

    private final ChangeSalesPolicy changeSalesPolicy;

    SalesPolicyChangedListener(ChangeSalesPolicy changeSalesPolicy) {
        this.changeSalesPolicy = changeSalesPolicy;
    }

    @ApplicationModuleListener
    void on(SalesPolicyChanged message) {
        var policy = message.salesPolicy();
        changeSalesPolicy.change(
                message.showId(), new SalesPolicy(policy.version(), policy.salesOpenAt(), policy.maxTicketsPerBuyer()));
    }
}
