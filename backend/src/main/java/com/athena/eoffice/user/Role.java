package com.athena.eoffice.user;

/**
 * Application roles — maps to the role column in the users table.
 * Spring Security authority string: "ROLE_<name>"
 */
public enum Role {
    ADMIN,
    DEPARTMENT_HEAD,
    TEAM_HEAD,
    EMPLOYEE
}
