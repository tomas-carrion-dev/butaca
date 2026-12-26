package com.butaca.core.catalog.infrastructure;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface ShowRepository extends Repository<ShowEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ShowEntity> findByIdAndOrganizerId(UUID id, UUID organizerId);

    Optional<ShowEntity> findByIdAndPublishedAtIsNotNull(UUID id);

    /** With their rows, so the number of queries does not depend on how many there are. */
    @Query("SELECT s FROM SectionEntity s LEFT JOIN FETCH s.rows WHERE s.show.id = :show ORDER BY s.position")
    List<SectionEntity> findSections(UUID show);

    @Query(value = "SELECT now()", nativeQuery = true)
    Instant now();

    @Query(value = "SELECT NOT EXISTS (SELECT FROM catalog.show)", nativeQuery = true)
    boolean isEmpty();

    /** They sort by time, and thousands of them need one query. */
    @Query(value = "SELECT uuidv7() FROM generate_series(1, :count)", nativeQuery = true)
    List<UUID> newIds(int count);
}
