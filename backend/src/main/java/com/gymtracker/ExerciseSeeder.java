package com.gymtracker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Loads the built-in exercise library once, when the table has no built-in rows. */
@Component
public class ExerciseSeeder implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(ExerciseSeeder.class);
    private final JdbcClient jdbc;
    private final ObjectMapper mapper;
    private final String imageBase;

    public ExerciseSeeder(JdbcClient jdbc, ObjectMapper mapper, @Value("${app.exercise-image-base}") String imageBase) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.imageBase = imageBase.endsWith("/") ? imageBase.substring(0, imageBase.length() - 1) : imageBase;
    }

    @Override
    public void run(String... args) throws Exception {
        int existing = jdbc.sql("select count(*) from exercises where is_custom=false").query(Integer.class).single();
        if (existing > 0) return;
        try (InputStream in = new ClassPathResource("seed/exercises.json").getInputStream()) {
            JsonNode all = mapper.readTree(in);
            for (JsonNode x : all) {
                JsonNode primary = x.path("primaryMuscles");
                JsonNode images = x.path("images");
                List<String> steps = new ArrayList<>();
                x.path("instructions").forEach(s -> steps.add(s.asText()));
                jdbc.sql("insert into exercises(name,muscle_group,equipment,instructions,image_url,is_custom,external_id)"
                                + " values (:n,:m,:e,:i,:img,false,:x) on conflict (external_id) do nothing")
                        .param("n", x.path("name").asText())
                        .param("m", primary.isEmpty() ? null : primary.get(0).asText())
                        .param("e", x.path("equipment").isNull() ? null : x.path("equipment").asText(null))
                        .param("i", String.join("\n", steps))
                        .param("img", images.isEmpty() ? null : imageBase + "/" + images.get(0).asText())
                        .param("x", x.path("id").asText())
                        .update();
            }
            log.info("Seeded {} built-in exercises", all.size());
        }
    }
}
