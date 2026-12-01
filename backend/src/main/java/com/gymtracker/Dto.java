package com.gymtracker;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

public final class Dto {
    private Dto() {}

    public static Instant ts(ResultSet rs, String col) throws SQLException {
        OffsetDateTime t = rs.getObject(col, OffsetDateTime.class);
        return t == null ? null : t.toInstant();
    }

    // auth
    public record RegisterReq(@NotBlank @Email String email, @NotBlank @Size(min = 8, max = 100) String password,
                              @NotBlank @Size(max = 100) String displayName) {}
    public record LoginReq(@NotBlank String email, @NotBlank String password) {}
    public record UserRes(Long id, String email, String displayName) {}
    public record AuthRes(String token, UserRes user) {}

    // exercises
    public record ExerciseDto(Long id, String name, String muscleGroup, String equipment, String instructions,
                              String imageUrl, boolean custom) {}
    public record ExerciseReq(@NotBlank @Size(max = 200) String name, @Size(max = 60) String muscleGroup,
                              @Size(max = 60) String equipment, String instructions) {}

    // templates
    public record TemplateItemReq(@NotNull Long exerciseId, @Min(1) @Max(50) Integer targetSets,
                                  @Min(1) @Max(200) Integer targetReps) {}
    public record TemplateReq(@NotBlank @Size(max = 120) String name, String notes,
                              @Valid @NotNull List<TemplateItemReq> exercises) {}
    public record TemplateItemDto(Long exerciseId, String name, String imageUrl, String muscleGroup,
                                  Integer targetSets, Integer targetReps) {}
    public record TemplateDto(Long id, String name, String notes, int exerciseCount, List<TemplateItemDto> exercises) {}

    // workouts
    public record StartReq(Long templateId) {}
    public record AddExerciseReq(@NotNull Long exerciseId) {}
    public record SetReq(@Min(0) @Max(1000) int reps, @NotNull @DecimalMin("0") @DecimalMax("2000") BigDecimal weightKg,
                         boolean warmup) {}
    public record SetDto(Long id, int setNumber, int reps, BigDecimal weightKg, boolean warmup) {}
    public record SessionExerciseDto(Long id, Long exerciseId, String name, String imageUrl, String muscleGroup,
                                     int position, Instant startedAt, Instant endedAt, List<SetDto> sets) {}
    public record WorkoutDto(Long id, String name, String status, Instant startedAt, Instant endedAt,
                             Instant serverTime, List<SessionExerciseDto> exercises) {}
    public record WorkoutSummary(Long id, String name, String status, Instant startedAt, Instant endedAt,
                                 int exerciseCount, int totalSets, BigDecimal volumeKg) {}
}
