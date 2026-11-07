package com.gymbooking.common;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

@Component
public class Database {
    private final JdbcClient jdbc;

    public Database(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public <T> Api.Page<T> page(String columns, String source, String orderBy, Map<String, ?> params,
                                Api.PageRequest request, RowMapper<T> mapper) {
        long count = jdbc.sql("SELECT count(*) " + source).params(params).query(Long.class).single();
        List<T> items = jdbc.sql("SELECT " + columns + " " + source + " ORDER BY " + orderBy
                        + " LIMIT :limit OFFSET :offset")
                .params(params).param("limit", request.size()).param("offset", request.offset())
                .query(mapper).list();
        return new Api.Page<>(items, request.page(), request.size(), count);
    }

    public static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }

    public static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
