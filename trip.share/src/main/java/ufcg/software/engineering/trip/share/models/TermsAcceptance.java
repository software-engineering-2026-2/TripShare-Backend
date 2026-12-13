package ufcg.software.engineering.trip.share.models;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Acceptance of one version of a legal document by a user (RF-01). */
@Entity
@Table(name = "terms_acceptances", uniqueConstraints = @UniqueConstraint(
        name = "uq_terms_acceptances", columnNames = {"user_id", "document", "version"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TermsAcceptance {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_terms_acceptances_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "text")
    private LegalDocument document;

    @Column(nullable = false, length = 20)
    private String version;

    @CreationTimestamp
    @Column(name = "accepted_at", nullable = false, updatable = false)
    private Instant acceptedAt;

    public static TermsAcceptance create(User user, LegalDocument document, String version) {
        TermsAcceptance acceptance = new TermsAcceptance();
        acceptance.user = Objects.requireNonNull(user);
        acceptance.document = Objects.requireNonNull(document);
        acceptance.version = Objects.requireNonNull(version);
        return acceptance;
    }
}
