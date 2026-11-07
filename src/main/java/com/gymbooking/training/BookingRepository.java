package com.gymbooking.training;

import com.gymbooking.common.Api;
import com.gymbooking.common.Database;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static com.gymbooking.common.Database.instant;
import static com.gymbooking.common.Database.utc;
import static com.gymbooking.training.TrainingRepository.TRAINING;

@Repository
class BookingRepository {
    private static final String SOURCE = "FROM bookings b JOIN trainings t ON t.id = b.training_id";
    private static final String COLUMNS = """
            b.id AS booking_id, b.training_id, b.student_id, b.status AS booking_status,
            b.created_at AS booked_at, b.updated_at AS booking_updated_at,
            """ + TrainingRepository.COLUMNS;
    private static final RowMapper<Booking> BOOKING = (row, index) -> new Booking(
            row.getLong("booking_id"), row.getLong("student_id"), row.getLong("training_id"),
            Booking.Status.valueOf(row.getString("booking_status")), instant(row, "booked_at"),
            instant(row, "booking_updated_at"), TRAINING.mapRow(row, index));

    private final JdbcClient jdbc;
    private final Database database;

    BookingRepository(JdbcClient jdbc, Database database) {
        this.jdbc = jdbc;
        this.database = database;
    }

    Optional<Long> insert(long trainingId, long studentId, Instant now) {
        return jdbc.sql("""
                INSERT INTO bookings (training_id, student_id, created_at, updated_at)
                VALUES (:training, :student, :now, :now)
                ON CONFLICT (training_id, student_id) WHERE status = 'CONFIRMED' DO NOTHING RETURNING id
                """).param("training", trainingId).param("student", studentId).param("now", utc(now))
                .query(Long.class).optional();
    }

    boolean hasActiveBooking(long trainingId, long studentId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM bookings
                    WHERE training_id = :training AND student_id = :student AND status = 'CONFIRMED')
                """).param("training", trainingId).param("student", studentId).query(Boolean.class).single();
    }

    Optional<Booking> find(long id) {
        return jdbc.sql("SELECT " + COLUMNS + " " + SOURCE + " WHERE b.id = :id")
                .param("id", id).query(BOOKING).optional();
    }

    void cancel(long id, Instant now) {
        jdbc.sql("UPDATE bookings SET status = 'CANCELLED', updated_at = :now WHERE id = :id")
                .param("id", id).param("now", utc(now)).update();
    }

    void cancelForTraining(long trainingId, Instant now) {
        jdbc.sql("""
                UPDATE bookings SET status = 'CANCELLED', updated_at = :now
                WHERE training_id = :training AND status = 'CONFIRMED'
                """).param("training", trainingId).param("now", utc(now)).update();
    }

    Api.Page<Booking> forStudent(long studentId, Api.PageRequest page) {
        return database.page(COLUMNS, SOURCE + " WHERE b.student_id = :student", "b.created_at DESC, b.id DESC",
                Map.of("student", studentId), page, BOOKING);
    }

    Api.Page<Attendee> attendees(long trainingId, Api.PageRequest page) {
        return database.page("b.id, b.student_id, u.first_name, u.last_name, u.nick_name, b.created_at",
                """
                FROM bookings b JOIN users u ON u.id = b.student_id
                WHERE b.training_id = :training AND b.status = 'CONFIRMED'
                """, "b.created_at, b.id", Map.of("training", trainingId), page,
                (row, index) -> new Attendee(row.getLong("id"), row.getLong("student_id"),
                        row.getString("first_name"), row.getString("last_name"), row.getString("nick_name"),
                        instant(row, "created_at")));
    }

    record Attendee(long bookingId, long studentId, String firstName, String lastName, String nickName, Instant bookedAt) {}
}
