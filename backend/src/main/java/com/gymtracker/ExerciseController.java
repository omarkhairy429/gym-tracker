package com.gymtracker;

import com.gymtracker.Dto.*;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class ExerciseController {
    static final RowMapper<ExerciseDto> MAP = (rs, i) -> new ExerciseDto(rs.getLong("id"), rs.getString("name"),
            rs.getString("muscle_group"), rs.getString("equipment"), rs.getString("instructions"),
            rs.getString("image_url"), rs.getBoolean("is_custom"));
    private static final String COLS = "id,name,muscle_group,equipment,instructions,image_url,is_custom";
    private static final Map<String, String> EXT = Map.of("image/jpeg", ".jpg", "image/png", ".png", "image/webp", ".webp");

    private final JdbcClient jdbc;
    private final String uploadDir;

    public ExerciseController(JdbcClient jdbc, @Value("${app.upload-dir}") String uploadDir) {
        this.jdbc = jdbc;
        this.uploadDir = uploadDir;
    }

    @GetMapping("/exercises")
    public List<ExerciseDto> list(@AuthenticationPrincipal Long u,
                                  @RequestParam(defaultValue = "") String q,
                                  @RequestParam(defaultValue = "") String muscle,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "40") int size) {
        size = Math.min(Math.max(size, 1), 100);
        String term = q.trim().toLowerCase();
        return jdbc.sql("select " + COLS + " from exercises where (owner_id is null or owner_id=:u)"
                        + " and (:q = '' or lower(name) like :like) and (:m = '' or muscle_group = :m)"
                        + " order by is_custom desc, name limit :size offset :off")
                .param("u", u).param("q", term).param("like", "%" + term + "%").param("m", muscle)
                .param("size", size).param("off", Math.max(page, 0) * size)
                .query(MAP).list();
    }

    @GetMapping("/exercises/{id}")
    public ExerciseDto get(@AuthenticationPrincipal Long u, @PathVariable long id) {
        return jdbc.sql("select " + COLS + " from exercises where id=:id and (owner_id is null or owner_id=:u)")
                .param("id", id).param("u", u).query(MAP).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Exercise not found"));
    }

    @GetMapping("/muscle-groups")
    public List<String> muscles() {
        return jdbc.sql("select distinct muscle_group from exercises where muscle_group is not null order by 1")
                .query(String.class).list();
    }

    @PostMapping("/exercises")
    @ResponseStatus(HttpStatus.CREATED)
    public ExerciseDto create(@AuthenticationPrincipal Long u, @Valid @RequestBody ExerciseReq r) {
        long id = jdbc.sql("insert into exercises(name,muscle_group,equipment,instructions,is_custom,owner_id)"
                        + " values (:n,:m,:e,:i,true,:u) returning id")
                .param("n", r.name().trim()).param("m", blankToNull(r.muscleGroup())).param("e", blankToNull(r.equipment()))
                .param("i", blankToNull(r.instructions())).param("u", u).query(Long.class).single();
        return get(u, id);
    }

    @PutMapping("/exercises/{id}")
    public ExerciseDto update(@AuthenticationPrincipal Long u, @PathVariable long id, @Valid @RequestBody ExerciseReq r) {
        int n = jdbc.sql("update exercises set name=:n,muscle_group=:m,equipment=:e,instructions=:i where id=:id and owner_id=:u")
                .param("n", r.name().trim()).param("m", blankToNull(r.muscleGroup())).param("e", blankToNull(r.equipment()))
                .param("i", blankToNull(r.instructions())).param("id", id).param("u", u).update();
        if (n == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Custom exercise not found");
        return get(u, id);
    }

    @DeleteMapping("/exercises/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Long u, @PathVariable long id) {
        int n = jdbc.sql("delete from exercises where id=:id and owner_id=:u").param("id", id).param("u", u).update();
        if (n == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Custom exercise not found");
    }

    @PostMapping("/exercises/{id}/image")
    public ExerciseDto upload(@AuthenticationPrincipal Long u, @PathVariable long id,
                              @RequestParam("file") MultipartFile file) throws IOException {
        String ext = EXT.get(file.getContentType());
        if (ext == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a JPG, PNG or WebP photo.");
        int owned = jdbc.sql("select count(*) from exercises where id=:id and owner_id=:u").param("id", id).param("u", u)
                .query(Integer.class).single();
        if (owned == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Custom exercise not found");
        Path dir = Path.of(uploadDir);
        Files.createDirectories(dir);
        String name = UUID.randomUUID() + ext;
        file.transferTo(dir.resolve(name));
        jdbc.sql("update exercises set image_url=:url where id=:id").param("url", "/media/uploads/" + name)
                .param("id", id).update();
        return get(u, id);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
