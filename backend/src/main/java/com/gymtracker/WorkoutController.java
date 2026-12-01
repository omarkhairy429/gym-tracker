package com.gymtracker;

import com.gymtracker.Dto.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Types;
import java.time.Instant;
import java.util.*;

/**
 * Every mutating endpoint returns the full WorkoutDto (including serverTime) so the client can simply
 * replace its state and recompute timers from the stored timestamps.
 */
@RestController
@RequestMapping("/api")
public class WorkoutController {
    private final JdbcClient jdbc;

    public WorkoutController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- start / read ----------

    @PostMapping("/workouts/start")
    @Transactional
    public WorkoutDto start(@AuthenticationPrincipal Long u, @RequestBody(required = false) StartReq req) {
        int active = jdbc.sql("select count(*) from workout_sessions where user_id=:u and status='ACTIVE'")
                .param("u", u).query(Integer.class).single();
        if (active > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Finish or discard your active workout first.");

        Long templateId = req == null ? null : req.templateId();
        String name = "Quick workout";
        if (templateId != null) {
            name = jdbc.sql("select name from workout_templates where id=:t and user_id=:u")
                    .param("t", templateId).param("u", u).query(String.class).optional()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Template not found"));
        }
        long id = jdbc.sql("insert into workout_sessions(user_id,template_id,name) values (:u,:t,:n) returning id")
                .param("u", u).param("t", templateId, Types.BIGINT).param("n", name).query(Long.class).single();
        if (templateId != null) { // snapshot, so later template edits never rewrite history
            jdbc.sql("insert into session_exercises(session_id,exercise_id,position)"
                            + " select :s, exercise_id, position from template_exercises where template_id=:t order by position")
                    .param("s", id).param("t", templateId).update();
        }
        return load(id, u);
    }

    @GetMapping("/workouts/active")
    public ResponseEntity<WorkoutDto> active(@AuthenticationPrincipal Long u) {
        Optional<Long> id = jdbc.sql("select id from workout_sessions where user_id=:u and status='ACTIVE'"
                + " order by started_at desc limit 1").param("u", u).query(Long.class).optional();
        return id.map(v -> ResponseEntity.ok(load(v, u))).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/workouts/{id}")
    public WorkoutDto get(@AuthenticationPrincipal Long u, @PathVariable long id) {
        return load(id, u);
    }

    @GetMapping("/workouts")
    public List<WorkoutSummary> history(@AuthenticationPrincipal Long u, @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        size = Math.min(Math.max(size, 1), 100);
        String sets = " from session_sets s join session_exercises se on se.id=s.session_exercise_id"
                + " where se.session_id=w.id and not s.is_warmup";
        return jdbc.sql("select w.id,w.name,w.status,w.started_at,w.ended_at,"
                        + " (select count(*) from session_exercises se where se.session_id=w.id) ec,"
                        + " (select count(*)" + sets + ") ts,"
                        + " (select coalesce(sum(s.reps*s.weight_kg),0)" + sets + ") vol"
                        + " from workout_sessions w where w.user_id=:u and w.status='FINISHED'"
                        + " order by w.started_at desc limit :size offset :off")
                .param("u", u).param("size", size).param("off", Math.max(page, 0) * size)
                .query((rs, i) -> new WorkoutSummary(rs.getLong("id"), rs.getString("name"), rs.getString("status"),
                        Dto.ts(rs, "started_at"), Dto.ts(rs, "ended_at"), rs.getInt("ec"), rs.getInt("ts"),
                        rs.getBigDecimal("vol")))
                .list();
    }

    @GetMapping("/exercises/{exerciseId}/last-performance")
    public List<SetDto> lastPerformance(@AuthenticationPrincipal Long u, @PathVariable long exerciseId) {
        return jdbc.sql("select s.id,s.set_number,s.reps,s.weight_kg,s.is_warmup from session_sets s"
                        + " where s.session_exercise_id = (select se.id from session_exercises se"
                        + "   join workout_sessions w on w.id=se.session_id"
                        + "   where w.user_id=:u and w.status='FINISHED' and se.exercise_id=:e"
                        + "   and exists (select 1 from session_sets x where x.session_exercise_id=se.id)"
                        + "   order by w.started_at desc limit 1)"
                        + " order by s.set_number")
                .param("u", u).param("e", exerciseId)
                .query((rs, i) -> new SetDto(rs.getLong("id"), rs.getInt("set_number"), rs.getInt("reps"),
                        rs.getBigDecimal("weight_kg"), rs.getBoolean("is_warmup")))
                .list();
    }

    // ---------- mutations ----------

    @PostMapping("/workouts/{id}/exercises")
    @Transactional
    public WorkoutDto addExercise(@AuthenticationPrincipal Long u, @PathVariable long id,
                                  @Valid @RequestBody AddExerciseReq r) {
        requireActive(id, u);
        int n = jdbc.sql("insert into session_exercises(session_id,exercise_id,position)"
                        + " select :s, e.id, (select coalesce(max(position),-1)+1 from session_exercises where session_id=:s)"
                        + " from exercises e where e.id=:e and (e.owner_id is null or e.owner_id=:u)")
                .param("s", id).param("e", r.exerciseId()).param("u", u).update();
        if (n == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown exercise");
        return load(id, u);
    }

    @PostMapping("/workouts/{id}/exercises/{seId}/start")
    @Transactional
    public WorkoutDto startExercise(@AuthenticationPrincipal Long u, @PathVariable long id, @PathVariable long seId) {
        requireActive(id, u);
        requireSessionExercise(id, seId);
        // only one exercise runs at a time
        jdbc.sql("update session_exercises set ended_at=now() where session_id=:s and started_at is not null"
                + " and ended_at is null and id<>:se").param("s", id).param("se", seId).update();
        jdbc.sql("update session_exercises set started_at=now(), ended_at=null where id=:se").param("se", seId).update();
        return load(id, u);
    }

    @PostMapping("/workouts/{id}/exercises/{seId}/finish")
    @Transactional
    public WorkoutDto finishExercise(@AuthenticationPrincipal Long u, @PathVariable long id, @PathVariable long seId) {
        requireActive(id, u);
        requireSessionExercise(id, seId);
        jdbc.sql("update session_exercises set ended_at=now() where id=:se and started_at is not null and ended_at is null")
                .param("se", seId).update();
        return load(id, u);
    }

    @PostMapping("/workouts/{id}/exercises/{seId}/sets")
    @Transactional
    public WorkoutDto addSet(@AuthenticationPrincipal Long u, @PathVariable long id, @PathVariable long seId,
                             @Valid @RequestBody SetReq r) {
        requireActive(id, u);
        requireSessionExercise(id, seId);
        jdbc.sql("update session_exercises set started_at=coalesce(started_at, now()), ended_at=null where id=:se")
                .param("se", seId).update();
        jdbc.sql("insert into session_sets(session_exercise_id,set_number,reps,weight_kg,is_warmup)"
                        + " values (:se,(select coalesce(max(set_number),0)+1 from session_sets where session_exercise_id=:se),:r,:w,:wu)")
                .param("se", seId).param("r", r.reps()).param("w", r.weightKg()).param("wu", r.warmup()).update();
        return load(id, u);
    }

    @PutMapping("/workouts/{id}/sets/{setId}")
    public WorkoutDto updateSet(@AuthenticationPrincipal Long u, @PathVariable long id, @PathVariable long setId,
                                @Valid @RequestBody SetReq r) {
        requireActive(id, u);
        int n = jdbc.sql("update session_sets set reps=:r, weight_kg=:w, is_warmup=:wu where id=:sid and session_exercise_id in"
                        + " (select id from session_exercises where session_id=:s)")
                .param("r", r.reps()).param("w", r.weightKg()).param("wu", r.warmup()).param("sid", setId).param("s", id)
                .update();
        if (n == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Set not found");
        return load(id, u);
    }

    @DeleteMapping("/workouts/{id}/sets/{setId}")
    public WorkoutDto deleteSet(@AuthenticationPrincipal Long u, @PathVariable long id, @PathVariable long setId) {
        requireActive(id, u);
        int n = jdbc.sql("delete from session_sets where id=:sid and session_exercise_id in"
                + " (select id from session_exercises where session_id=:s)").param("sid", setId).param("s", id).update();
        if (n == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Set not found");
        return load(id, u);
    }

    @PostMapping("/workouts/{id}/finish")
    @Transactional
    public WorkoutDto finish(@AuthenticationPrincipal Long u, @PathVariable long id) {
        requireActive(id, u);
        jdbc.sql("update session_exercises set ended_at=now() where session_id=:s and started_at is not null and ended_at is null")
                .param("s", id).update();
        jdbc.sql("update workout_sessions set status='FINISHED', ended_at=now() where id=:s").param("s", id).update();
        return load(id, u);
    }

    @DeleteMapping("/workouts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void discard(@AuthenticationPrincipal Long u, @PathVariable long id) {
        int n = jdbc.sql("delete from workout_sessions where id=:id and user_id=:u").param("id", id).param("u", u).update();
        if (n == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Workout not found");
    }

    // ---------- helpers ----------

    private void requireActive(long id, long u) {
        String status = jdbc.sql("select status from workout_sessions where id=:id and user_id=:u")
                .param("id", id).param("u", u).query(String.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workout not found"));
        if (!"ACTIVE".equals(status)) throw new ResponseStatusException(HttpStatus.CONFLICT, "This workout is already finished.");
    }

    private void requireSessionExercise(long sessionId, long seId) {
        int n = jdbc.sql("select count(*) from session_exercises where id=:se and session_id=:s")
                .param("se", seId).param("s", sessionId).query(Integer.class).single();
        if (n == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exercise not in this workout");
    }

    private WorkoutDto load(long id, long u) {
        record Head(String name, String status, Instant startedAt, Instant endedAt) {}
        Head h = jdbc.sql("select name,status,started_at,ended_at from workout_sessions where id=:id and user_id=:u")
                .param("id", id).param("u", u)
                .query((rs, i) -> new Head(rs.getString("name"), rs.getString("status"), Dto.ts(rs, "started_at"),
                        Dto.ts(rs, "ended_at")))
                .optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workout not found"));

        record SetRow(long seId, SetDto set) {}
        Map<Long, List<SetDto>> setsBy = new HashMap<>();
        jdbc.sql("select s.id,s.session_exercise_id,s.set_number,s.reps,s.weight_kg,s.is_warmup from session_sets s"
                        + " join session_exercises se on se.id=s.session_exercise_id where se.session_id=:id order by s.set_number")
                .param("id", id)
                .query((rs, i) -> new SetRow(rs.getLong("session_exercise_id"),
                        new SetDto(rs.getLong("id"), rs.getInt("set_number"), rs.getInt("reps"),
                                rs.getBigDecimal("weight_kg"), rs.getBoolean("is_warmup"))))
                .list().forEach(r -> setsBy.computeIfAbsent(r.seId(), k -> new ArrayList<>()).add(r.set()));

        List<SessionExerciseDto> exercises = jdbc.sql("select se.id,se.exercise_id,e.name,e.image_url,e.muscle_group,se.position,"
                        + " se.started_at,se.ended_at from session_exercises se join exercises e on e.id=se.exercise_id"
                        + " where se.session_id=:id order by se.position, se.id")
                .param("id", id)
                .query((rs, i) -> new SessionExerciseDto(rs.getLong("id"), rs.getLong("exercise_id"), rs.getString("name"),
                        rs.getString("image_url"), rs.getString("muscle_group"), rs.getInt("position"),
                        Dto.ts(rs, "started_at"), Dto.ts(rs, "ended_at"),
                        setsBy.getOrDefault(rs.getLong("id"), List.of())))
                .list();
        return new WorkoutDto(id, h.name(), h.status(), h.startedAt(), h.endedAt(), Instant.now(), exercises);
    }
}
