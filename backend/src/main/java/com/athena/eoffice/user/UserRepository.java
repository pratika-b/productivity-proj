package com.athena.eoffice.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Spring Data JPA repository for {@link User}.
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByEmployeeId(String employeeId);

    Optional<User> findByEmployeeId(String employeeId);

    java.util.List<User> findByEmployeeIdIn(java.util.Collection<String> employeeIds);

    java.util.List<User> findByTeamId(Long teamId);

    java.util.List<User> findByRole(Role role);

    @org.springframework.data.jpa.repository.Query("select u.id from User u where u.active = true order by u.id")
    java.util.List<Long> findActiveIds();
}
