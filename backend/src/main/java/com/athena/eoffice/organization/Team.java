package com.athena.eoffice.organization;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "teams",
       uniqueConstraints = @UniqueConstraint(name = "uk_team_name_dept", columnNames = {"name", "department_id"}),
       indexes = @Index(name = "ix_team_dept", columnList = "department_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Team {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 200)
    private String name;
    @Column(name = "department_id", nullable = false)
    private Long departmentId;
}
