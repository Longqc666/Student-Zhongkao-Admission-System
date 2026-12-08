package com.zhongkao.admission.repository;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class ImportRequestRepository {
    private final JdbcTemplate jdbc;

    public ImportRequestRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Record> find(String requestId) {
        try {
            return Optional.of(jdbc.queryForObject(
                    "SELECT request_id, content_hash, data_version, row_count, warning_count "
                            + "FROM import_request WHERE request_id = ?",
                    (rs, rowNum) -> new Record(
                            rs.getString("request_id"), rs.getString("content_hash"),
                            rs.getString("data_version"), rs.getInt("row_count"),
                            rs.getInt("warning_count")),
                    requestId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public void save(String requestId, String contentHash, String dataVersion, int rows, int warnings) {
        jdbc.update("INSERT INTO import_request(request_id, content_hash, data_version, row_count, "
                        + "warning_count) VALUES (?, ?, ?, ?, ?)",
                requestId, contentHash, dataVersion, rows, warnings);
    }

    public record Record(String requestId, String contentHash, String dataVersion,
                         int rowCount, int warningCount) {
    }
}
