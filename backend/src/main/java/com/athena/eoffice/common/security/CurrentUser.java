package com.athena.eoffice.common.security;

import com.athena.eoffice.common.exception.ForbiddenException;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Resolves the authenticated {@link User} (JWT principal is the e-mail) and scope helpers. */
@Component
@RequiredArgsConstructor
public class CurrentUser {

    private final UserRepository users;

    public User get() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !(a.getPrincipal() instanceof String email)) {
            throw new ForbiddenException("Not authenticated");
        }
        return users.findByEmail(email).orElseThrow(() -> new ForbiddenException("Unknown user"));
    }

    /** True when {@code actor} may see/manage data about {@code target} (self, admin, or head of the target's unit). */
    public static boolean canAccessUser(User actor, User target) {
        if (actor.getId().equals(target.getId()) || actor.getRole() == Role.ADMIN) return true;
        if (actor.getRole() == Role.DEPARTMENT_HEAD) {
            return actor.getDepartmentId() != null && actor.getDepartmentId().equals(target.getDepartmentId());
        }
        if (actor.getRole() == Role.TEAM_HEAD) {
            return actor.getTeamId() != null && actor.getTeamId().equals(target.getTeamId());
        }
        return false;
    }
}
