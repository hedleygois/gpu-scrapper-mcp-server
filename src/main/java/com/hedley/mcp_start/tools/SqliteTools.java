package com.hedley.mcp_start.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class SqliteTools {

    private final JdbcTemplate jdbcTemplate;

    public SqliteTools(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record SqlQueryInput(String sql) {}

    public record SqlQueryResult(
            List<String> columns,
            List<List<Object>> rows,
            int rowCount
    ) {}

    public record SchemaTable(String table, List<String> columns) {}

    public record SchemaResult(List<SchemaTable> tables) {}

    @Tool(
            name = "get_sqlite_schema",
            description = "Return a concise schema of the SQLite database (non-internal tables only). Use this before writing queries."
    )
    public SchemaResult getSqliteSchema() {
        List<String> tableNames = jdbcTemplate.queryForList(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name",
                String.class
        );

        List<SchemaTable> tables = tableNames.stream()
                .map(tableName -> {
                    List<Map<String, Object>> tableInfo = jdbcTemplate.queryForList("PRAGMA table_info(" + tableName + ")");
                    List<String> columns = tableInfo.stream()
                            .map(row -> row.get("name").toString())
                            .toList();
                    return new SchemaTable(tableName, columns);
                })
                .toList();

        return new SchemaResult(tables);
    }

    @Tool(
            name = "query_sqlite",
            description = "Execute a safe, single-statement, read-only SELECT query against SQLite and return rows. Automatically applies LIMIT 1000 if not present."
    )
    public SqlQueryResult querySqlite(SqlQueryInput input) {
        String sql = input.sql().trim();

        validateReadOnlySelect(sql);

        String sqlWithLimit = ensureLimit(sql, 1000);

        List<Map<String, Object>> rowsAsMaps;
        try {
            rowsAsMaps = jdbcTemplate.queryForList(sqlWithLimit);
        } catch (DataAccessException ex) {
            String message = ex.getMostSpecificCause() != null ? 
                    ex.getMostSpecificCause().getMessage() : ex.getMessage();
            throw new IllegalArgumentException("Query failed: " + message);
        }

        if (rowsAsMaps.isEmpty()) {
            return new SqlQueryResult(List.of(), List.of(), 0);
        }

        List<String> columns = List.copyOf(rowsAsMaps.get(0).keySet());
        List<List<Object>> rows = rowsAsMaps.stream()
                .map(row -> columns.stream().map(row::get).toList())
                .toList();

        return new SqlQueryResult(columns, rows, rows.size());
    }

    private void validateReadOnlySelect(String sql) {
        String lowered = sql.toLowerCase();

        if (lowered.contains(";")) {
            throw new IllegalArgumentException("Only a single statement is allowed (no semicolons).");
        }
        if (!lowered.startsWith("select")) {
            throw new IllegalArgumentException("Only SELECT statements are allowed.");
        }

        List<String> forbidden = List.of(
                "insert", "update", "delete", "create", "drop", "alter",
                "truncate", "attach", "detach", "vacuum", "reindex", "replace"
        );

        boolean containsForbidden = forbidden.stream().anyMatch(lowered::contains);
        if (containsForbidden) {
            throw new IllegalArgumentException("Statement must be read-only SELECT without DDL/DML.");
        }
    }

    private String ensureLimit(String sql, int limit) {
        String lowered = sql.toLowerCase();
        return lowered.contains(" limit ") ? sql : sql + " LIMIT " + limit;
    }
}
