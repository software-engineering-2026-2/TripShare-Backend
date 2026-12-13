package ufcg.software.engineering.trip.share.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ufcg.software.engineering.trip.share.models.Destination;

public interface DestinationRepository extends JpaRepository<Destination, UUID> {
    Optional<Destination> findBySourceAndExternalId(String source, String externalId);

    List<Destination> findBySourceAndExternalIdIn(String source, Collection<String> externalIds);

    /**
     * Saved destinations the user can find, by the start of the name. Manual ones belong only to their author.
     * The prefix must escape LIKE wildcards with '!'; an empty country means any.
     */
    @Query("""
            SELECT d FROM Destination d
            WHERE lower(d.name) LIKE lower(concat(:escapedPrefix, '%')) ESCAPE '!'
              AND (:country = '' OR d.countryCode = :country)
              AND (d.source <> 'MANUAL' OR d.createdBy.id = :userId)
            ORDER BY d.name, d.region NULLS LAST, d.municipality NULLS LAST, d.id
            """)
    List<Destination> findVisibleByNamePrefix(String escapedPrefix, String country, UUID userId, Limit limit);
}
