package com.gymtracker;

import com.gymtracker.Dto.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/templates")
public class TemplateController {
    private final JdbcClient jdbc;

    public TemplateController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public List<TemplateDto> list(@AuthenticationPrincipal Long u) {
        return jdbc.sql("select t.id,t.name,t.notes,(select count(*) from template_exercises x where x.template_id=t.id) c"
                        + " from workout_templates t where t.user_id=:u order by t.created_at desc")
                .param("u", u)
                .query((rs, i) -> new TemplateDto(rs.getLong("id"), rs.getString("name"), rs.getString("notes"),
                        rs.getInt("c"), List.of()))
                .list();
    }

    @GetMapping("/{id}")
    public TemplateDto get(@AuthenticationPrincipal Long u, @PathVariable long id) {
        TemplateDto t = jdbc.sql("select id,name,notes from workout_templates where id=:id and user_id=:u")
                .param("id", id).param("u", u)
                .query((rs, i) -> new TemplateDto(rs.getLong("id"), rs.getString("name"), rs.getString("notes"), 0, List.of()))
                .optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Template not found"));
        List<TemplateItemDto> items = jdbc.sql("select te.exercise_id,e.name,e.image_url,e.muscle_group,te.target_sets,te.target_reps"
                        + " from template_exercises te join exercises e on e.id=te.exercise_id"
                        + " where te.template_id=:t order by te.position")
                .param("t", id)
                .query((rs, i) -> new TemplateItemDto(rs.getLong("exercise_id"), rs.getString("name"),
                        rs.getString("image_url"), rs.getString("muscle_group"),
                        rs.getObject("target_sets", Integer.class), rs.getObject("target_reps", Integer.class)))
                .list();
        return new TemplateDto(t.id(), t.name(), t.notes(), items.size(), items);
    }

    @PostMapping
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public TemplateDto create(@AuthenticationPrincipal Long u, @Valid @RequestBody TemplateReq r) {
        long id = jdbc.sql("insert into workout_templates(user_id,name,notes) values (:u,:n,:no) returning id")
                .param("u", u).param("n", r.name().trim()).param("no", r.notes()).query(Long.class).single();
        saveItems(id, u, r.exercises());
        return get(u, id);
    }

    @PutMapping("/{id}")
    @Transactional
    public TemplateDto update(@AuthenticationPrincipal Long u, @PathVariable long id, @Valid @RequestBody TemplateReq r) {
        int n = jdbc.sql("update workout_templates set name=:n,notes=:no where id=:id and user_id=:u")
                .param("n", r.name().trim()).param("no", r.notes()).param("id", id).param("u", u).update();
        if (n == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Template not found");
        jdbc.sql("delete from template_exercises where template_id=:t").param("t", id).update();
        saveItems(id, u, r.exercises());
        return get(u, id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Long u, @PathVariable long id) {
        int n = jdbc.sql("delete from workout_templates where id=:id and user_id=:u").param("id", id).param("u", u).update();
        if (n == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Template not found");
    }

    /** Inserts only exercises the user may use (built-in or their own). */
    private void saveItems(long templateId, long userId, List<TemplateItemReq> items) {
        int pos = 0;
        for (TemplateItemReq it : items) {
            int n = jdbc.sql("insert into template_exercises(template_id,exercise_id,position,target_sets,target_reps)"
                            + " select :t, e.id, :p, :s, :r from exercises e"
                            + " where e.id=:e and (e.owner_id is null or e.owner_id=:u)")
                    .param("t", templateId).param("p", pos++).param("s", it.targetSets(), java.sql.Types.INTEGER)
                    .param("r", it.targetReps(), java.sql.Types.INTEGER).param("e", it.exerciseId()).param("u", userId)
                    .update();
            if (n == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown exercise " + it.exerciseId());
        }
    }
}
