package com.gymbooking.training;

import com.gymbooking.common.Api;
import com.gymbooking.common.Database;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static com.gymbooking.common.Database.instant;
import static com.gymbooking.common.Database.utc;

@Repository
class TrainingRepository {
    static final String EFFECTIVE_STATUS = """
            CASE WHEN t.status = 'OPEN' AND t.end_time <= CURRENT_TIMESTAMP
                THEN 'COMPLETED' ELSE t.status END
            """;
    static final String COLUMNS = """
            t.id, t.trainer_id, t.title, t.description, t.location, t.start_time, t.end_time,
            t.max_capacity, t.booked_count, t.created_at, t.updated_at,
            """ + EFFECTIVE_STATUS + " AS status";

    static final RowMapper<Training> TRAINING = (row, index) -> new Training(
            row.getLong("id"), row.getLong("trainer_id"), row.getString("title"), row.getString("description"),
            row.getString("location"), instant(row, "start_time"), instant(row, "end_time"),
            row.getInt("max_capacity"), row.getInt("booked_count"), Training.Status.valueOf(row.getString("status")),
            instant(row, "created_at"), instant(row, "updated_at"));

    private final JdbcClient jdbc;
    private final Database database;

    TrainingRepository(JdbcClient jdbc, Database database) {
        this.jdbc = jdbc;
        this.database = database;
    }

    Training insert(long trainerId, TrainingController.Create request, Instant start, Instant end) {
        return jdbc.sql("""
                INSERT INTO trainings (trainer_id, title, description, location, start_time, end_time, max_capacity)
                VALUES (:trainer, :title, :description, :location, :start, :end, :capacity)
                RETURNING *
                """).param("trainer", trainerId).param("title", request.title())
                .param("description", request.description(), Types.VARCHAR).param("location", request.location())
                .param("start", utc(start)).param("end", utc(end)).param("capacity", request.maxCapacity())
                .query(TRAINING).single();
    }

    Optional<Training> find(long id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM trainings t WHERE t.id = :id")
                .param("id", id).query(TRAINING).optional();
    }

    Optional<Training> lock(long id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM trainings t WHERE t.id = :id FOR UPDATE")
                .param("id", id).query(TRAINING).optional();
    }

    Api.Page<Training> catalog(Training.Status status, Instant from, Api.PageRequest page) {
        String source = "FROM trainings t WHERE (" + EFFECTIVE_STATUS + ") = :status";
        Map<String, Object> params = new HashMap<>();
        params.put("status", status.name());
        if (status == Training.Status.OPEN) {
            source += " AND t.start_time > CURRENT_TIMESTAMP";
        }
        if (from != null) {
            source += " AND t.start_time >= :from";
            params.put("from", utc(from));
        }
        return database.page(COLUMNS, source, "t.start_time, t.id", params, page, TRAINING);
    }

    Api.Page<Training> published(long trainerId, Api.PageRequest page) {
        return database.page(COLUMNS, "FROM trainings t WHERE t.trainer_id = :trainer", "t.start_time DESC, t.id DESC",
                Map.of("trainer", trainerId), page, TRAINING);
    }

    Training cancel(long id, Instant now) {
        return jdbc.sql("""
                UPDATE trainings SET status = 'CANCELLED', booked_count = 0, updated_at = :now
                WHERE id = :id RETURNING *
                """).param("id", id).param("now", utc(now)).query(TRAINING).single();
    }

    void changeBookedCount(long id, int delta, Instant now) {
        jdbc.sql("UPDATE trainings SET booked_count = booked_count + :delta, updated_at = :now WHERE id = :id")
                .param("id", id).param("delta", delta).param("now", utc(now)).update();
    }

    public boolean delete(long id) {
        return jdbc.sql("DELETE FROM trainings WHERE id = :id").param("id", id).update() == 1;
    }
}
