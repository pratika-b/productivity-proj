package com.athena.eoffice.user;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * Persistent user entity.
 *
 * Table: users
 * Contains credentials, role, and profile metadata.
 * Phase 3 will add department_id and team_id foreign keys.
 */
@Entity
@Table(
    name = "users",
    indexes = {
        @Index(name = "ix_users_team", columnList = "team_id"),
        @Index(name = "ix_users_dept", columnList = "department_id")
    },
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_users_email",       columnNames = "email"),
        @UniqueConstraint(name = "uk_users_employee_id", columnNames = "employee_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Email
    @Column(nullable = false, length = 255)
    private String email;

    @NotBlank
    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    /**
     * Employee ID from the organisation (e.g. GOV/2024/001).
     * Optional in Phase 2; required when e-Office integration is active.
     */
    @Column(name = "employee_id", length = 50)
    private String employeeId;

    /**
     * BCrypt-hashed password. NEVER store or log the plain-text password.
     */
    @NotBlank
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    /**
     * Inactive users cannot log in; their tokens are rejected.
     */
    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    /** Organisation unit assignment (nullable until assigned). Used for goal-scope and survey-group checks. */
    @Column(name = "department_id")
    private Long departmentId;

    @Column(name = "team_id")
    private Long teamId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
