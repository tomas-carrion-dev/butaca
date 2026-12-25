package com.butaca.core.catalog;

import static com.butaca.core.catalog.CatalogScenario.ORGANIZER;
import static com.butaca.core.catalog.ShowJson.aShow;
import static com.butaca.core.catalog.ShowJson.inDays;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.catalog.application.PublishShow;
import com.butaca.core.catalog.application.SetSalesPolicy;
import com.butaca.shared.OrganizerId;
import com.butaca.shared.ShowId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** The use cases can share a transaction, as the sample data does. Hibernate keeps the show in memory. */
@CatalogTest
class OneTransactionTest {

    @Autowired
    private CatalogScenario scenario;

    @Autowired
    private PublishedMessages messages;

    @Autowired
    private PublishShow publishShow;

    @Autowired
    private SetSalesPolicy setSalesPolicy;

    @Autowired
    private TransactionTemplate transaction;

    @Test
    void aShowThatWasJustPublishedStaysPublished() throws Exception {
        var show = scenario.draft(aShow());
        var id = new ShowId(show);
        var organizer = new OrganizerId(ORGANIZER);

        transaction.executeWithoutResult(_ -> {
            publishShow.publish(id, organizer);
            publishShow.publish(id, organizer);
            setSalesPolicy.set(id, organizer, inDays(3), 7);
        });

        assertThat(scenario.isPublished(show)).isTrue();
        assertThat(messages.published(show)).hasSize(1);
        assertThat(messages.policyChanges(show)).hasSize(1);
    }
}
