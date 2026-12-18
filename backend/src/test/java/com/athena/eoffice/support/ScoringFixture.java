package com.athena.eoffice.support;

import com.athena.eoffice.eoffice.*;
import com.athena.eoffice.goal.*;
import com.athena.eoffice.organization.Department;
import com.athena.eoffice.organization.Team;
import com.athena.eoffice.productivity.ScoreService;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Helpers to build employees with e-Office history of known shape. */
public abstract class ScoringFixture extends IntegrationTest {

    @Autowired protected IngestionService ingestion;
    @Autowired protected ScoreService scoreService;
    @Autowired protected GoalRepository goalRepo;
    @Autowired protected KeyResultRepository krRepo;

    protected static final Instant P1_START = Instant.parse("2026-06-01T00:00:00Z");
    protected static final Instant P1_END = Instant.parse("2026-07-01T00:00:00Z");
    protected static final Instant P2_START = Instant.parse("2026-07-01T00:00:00Z");
    protected static final Instant P2_END = Instant.parse("2026-08-01T00:00:00Z");

    protected Department d; protected Team t; protected User admin;

    protected void baseSetup() {
        d = dept(); t = team(d);
        admin = user(Role.ADMIN, null, null);
        scoreService.setWeights(0.40, 0.25, 0.20, 0.15, admin.getId());
    }

    protected User employee() { return user(Role.EMPLOYEE, d.getId(), t.getId()); }

    /**
     * One file lifecycle: received on {@code receivedAt}, optionally noted, disposed {@code disposeAfterHours} later.
     * Default SLA is 7 days, so disposeAfterHours <= 168 is on time.
     */
    protected void file(User u, Instant receivedAt, long disposeAfterHours, boolean noted) {
        String id = "T" + next();
        List<EOfficeEventDto> evs = new ArrayList<>();
        evs.add(new EOfficeEventDto(id + "-r", EventType.FILE_RECEIVED, "F-" + id, u.getEmployeeId(), null, receivedAt, "s", "NOCAT"));
        if (noted) evs.add(new EOfficeEventDto(id + "-n", EventType.FILE_NOTED, "F-" + id, u.getEmployeeId(), null, receivedAt.plusSeconds(3600), null, null));
        if (disposeAfterHours >= 0) {
            evs.add(new EOfficeEventDto(id + "-d", EventType.FILE_DISPOSED, "F-" + id, u.getEmployeeId(), null,
                    receivedAt.plusSeconds(disposeAfterHours * 3600), null, null));
        }
        ingestion.ingest(evs, admin.getId(), "test");
    }

    protected Goal individualGoal(User u, double progress) {
        Goal g = goalRepo.save(Goal.builder().level(GoalLevel.INDIVIDUAL).title("g").status(GoalStatus.ACTIVE).progress(progress)
                .startDate(LocalDate.of(2026, 1, 1)).dueDate(LocalDate.of(2026, 12, 31)).ownerId(u.getId())
                .teamId(u.getTeamId()).departmentId(u.getDepartmentId()).createdAt(Instant.now()).build());
        return g;
    }
}
