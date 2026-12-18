package com.athena.eoffice.goal;

public enum GoalLevel {
    ORGANIZATION, DEPARTMENT, TEAM, INDIVIDUAL;

    /** The level a parent goal must have, or null for the root level. */
    public GoalLevel parentLevel() {
        return switch (this) {
            case ORGANIZATION -> null;
            case DEPARTMENT -> ORGANIZATION;
            case TEAM -> DEPARTMENT;
            case INDIVIDUAL -> TEAM;
        };
    }
}
