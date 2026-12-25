package com.butaca.core.catalog;

import com.butaca.contracts.catalog.SalesPolicyChanged;
import com.butaca.contracts.catalog.ShowPublished;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.transaction.event.TransactionalEventListener;

/** Keeps the messages of Catalog whose transaction was committed. */
@TestComponent
public class PublishedMessages {

    private final List<ShowPublished> published = new CopyOnWriteArrayList<>();
    private final List<SalesPolicyChanged> policyChanges = new CopyOnWriteArrayList<>();

    @TransactionalEventListener
    void on(ShowPublished message) {
        published.add(message);
    }

    @TransactionalEventListener
    void on(SalesPolicyChanged message) {
        policyChanges.add(message);
    }

    public List<ShowPublished> published(UUID show) {
        return published.stream()
                .filter(message -> message.showId().value().equals(show))
                .toList();
    }

    public List<SalesPolicyChanged> policyChanges(UUID show) {
        return policyChanges.stream()
                .filter(message -> message.showId().value().equals(show))
                .toList();
    }
}
