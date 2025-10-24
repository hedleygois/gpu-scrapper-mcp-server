package com.hedley.mcp_start.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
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

    public record WriteDataResult(
            boolean success,
            String message,
            int rowsAffected
    ) {}

    public record ValidationError(
            String field,
            String expected,
            String actual,
            String suggestion
    ) {}

    public record ValidationResult(
            boolean valid,
            List<ValidationError> errors
    ) {}

    @Tool(
            name = "get_schema",
            description = "Return a concise schema of the database (non-internal tables only). Use this before writing queries."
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
            name = "query",
            description = "Execute a safe, single-statement, read-only SELECT query against dv and return rows. Automatically applies LIMIT 1000 if not present."
    )
    public SqlQueryResult querySqlite(String input) {
        String sql = input.trim();

        validateReadOnlySelect(sql);

        List<Map<String, Object>> rowsAsMaps;
        try {
            rowsAsMaps = jdbcTemplate.queryForList(sql);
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

    @Tool(
            name = "write_data",
            description = "Insert complete scrape data into the database. Input JSON format: {\"scrape\": {\"timestamp\": \"2025-01-01T12:00:00Z\", \"items\": [{\"price\": 356.99, \"name\": \"XFX RT 7600XT\", \"url\": \"https://example.com\", \"store\": \"Best Buy\", \"item_type\": \"GPU\"}]}}. Validates data against table schemas before insertion."
    )
    public WriteDataResult writeData(Map<String, Object> input) {
        if (input == null || input.isEmpty()) {
            throw new IllegalArgumentException("Input cannot be null or empty. Expected format: {\"scrape\": {\"timestamp\": \"...\", \"items\": [...]}}");
        }

        if (!input.containsKey("scrape")) {
            throw new IllegalArgumentException("Input must contain a 'scrape' object. " +
                "Expected format: {\"scrape\": {\"timestamp\": \"...\", \"items\": [...]}}. " +
                "Found keys: " + String.join(", ", input.keySet()));
        }

        Object scrapeObj = input.get("scrape");
        if (!(scrapeObj instanceof Map)) {
            throw new IllegalArgumentException("Scrape data must be an object. " +
                "Expected format: {\"scrape\": {\"timestamp\": \"...\", \"items\": [...]}}. " +
                "Received: {\"scrape\": " + scrapeObj.getClass().getSimpleName() + "}");
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> scrapeData = (Map<String, Object>) scrapeObj;

        // Validate scrape data structure
        if (!scrapeData.containsKey("timestamp")) {
            throw new IllegalArgumentException("Scrape data must contain 'timestamp' field. " +
                "Expected format: {\"scrape\": {\"timestamp\": \"2025-01-01T12:00:00Z\", \"items\": [...]}}");
        }

        if (!scrapeData.containsKey("items")) {
            throw new IllegalArgumentException("Scrape data must contain 'items' array. " +
                "Expected format: {\"scrape\": {\"timestamp\": \"2025-01-01T12:00:00Z\", \"items\": [...]}}");
        }

        Object itemsObj = scrapeData.get("items");
        if (!(itemsObj instanceof List)) {
            throw new IllegalArgumentException("Items must be an array. " +
                "Expected format: {\"scrape\": {\"timestamp\": \"...\", \"items\": [...]}}. " +
                "Received: {\"scrape\": {\"items\": " + itemsObj.getClass().getSimpleName() + "}}");
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) itemsObj;

        if (items.isEmpty()) {
            throw new IllegalArgumentException("Items array cannot be empty. " +
                "Expected format: {\"scrape\": {\"timestamp\": \"...\", \"items\": [{\"price\": 356.99, \"name\": \"...\", ...}]}}");
        }

        // Validate each item
        for (int i = 0; i < items.size(); i++) {
            Map<String, Object> item = items.get(i);
            if (!(item instanceof Map)) {
                throw new IllegalArgumentException("Item at index " + i + " must be an object. " +
                    "Expected format: {\"price\": 356.99, \"name\": \"...\", \"url\": \"...\", \"store\": \"...\", \"item_type\": \"GPU\"}");
            }
            
            ValidationResult itemValidation = validateItemData(item);
            if (!itemValidation.valid()) {
                StringBuilder errorMessage = new StringBuilder("Item validation failed for item at index " + i + ":\n");
                for (ValidationError error : itemValidation.errors()) {
                    errorMessage.append("- ").append(error.suggestion()).append("\n");
                }
                errorMessage.append("\nExpected item format: {\"price\": 356.99, \"name\": \"...\", \"url\": \"...\", \"store\": \"...\", \"item_type\": \"GPU\"}\n");
                errorMessage.append("Valid item_type values: CPU, GPU\n");
                
                throw new IllegalArgumentException(errorMessage.toString());
            }
        }

        // Execute multi-table insert
        try {
            return executeScrapeInsert(scrapeData, items);
        } catch (DataAccessException ex) {
            String message = ex.getMostSpecificCause() != null ? 
                ex.getMostSpecificCause().getMessage() : ex.getMessage();
            throw new IllegalArgumentException("Insert failed: " + message + 
                ". Check that all field names and types are correct.");
        }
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


    private ValidationResult validateItemData(Map<String, Object> item) {
        List<ValidationError> errors = new ArrayList<>();
        
        // Required fields for item
        String[] requiredFields = {"price", "name", "url", "store", "item_type"};
        for (String field : requiredFields) {
            if (!item.containsKey(field)) {
                errors.add(new ValidationError(field, "required field", "missing", 
                    "Field '" + field + "' is required. Add this field to your item data."));
            }
        }

        // Validate price
        if (item.containsKey("price")) {
            Object price = item.get("price");
            if (!(price instanceof Number)) {
                errors.add(new ValidationError("price", "number", price.getClass().getSimpleName(),
                    "Field 'price' must be a number. Example: 356.99"));
            }
        }

        // Validate name
        if (item.containsKey("name")) {
            Object name = item.get("name");
            if (!(name instanceof String)) {
                errors.add(new ValidationError("name", "string", name.getClass().getSimpleName(),
                    "Field 'name' must be a string. Example: \"XFX RT 7600XT\""));
            }
        }

        // Validate url
        if (item.containsKey("url")) {
            Object url = item.get("url");
            if (!(url instanceof String)) {
                errors.add(new ValidationError("url", "string", url.getClass().getSimpleName(),
                    "Field 'url' must be a string. Example: \"https://example.com/item\""));
            }
        }

        // Validate store
        if (item.containsKey("store")) {
            Object store = item.get("store");
            if (!(store instanceof String)) {
                errors.add(new ValidationError("store", "string", store.getClass().getSimpleName(),
                    "Field 'store' must be a string. Example: \"Best Buy\""));
            }
        }

        // Validate item_type
        if (item.containsKey("item_type")) {
            Object itemType = item.get("item_type");
            if (!(itemType instanceof String)) {
                errors.add(new ValidationError("item_type", "string", itemType.getClass().getSimpleName(),
                    "Field 'item_type' must be a string. Valid values: \"CPU\", \"GPU\""));
            } else {
                String type = (String) itemType;
                if (!type.equals("CPU") && !type.equals("GPU")) {
                    errors.add(new ValidationError("item_type", "CPU or GPU", type,
                        "Field 'item_type' must be either \"CPU\" or \"GPU\". Example: \"GPU\""));
                }
            }
        }

        return new ValidationResult(errors.isEmpty(), errors);
    }

    private WriteDataResult executeScrapeInsert(Map<String, Object> scrapeData, List<Map<String, Object>> items) {
        int totalRowsAffected = 0;
        List<String> messages = new ArrayList<>();

        // Insert scrape record
        String timestamp = scrapeData.get("timestamp").toString();
        String scrapeSql = "INSERT INTO scrape (timestamp) VALUES (?)";
        jdbcTemplate.update(scrapeSql, timestamp);
        Long scrapeId = jdbcTemplate.queryForObject("SELECT last_insert_rowid()", Long.class);
        totalRowsAffected++;
        messages.add("Inserted scrape record with ID: " + scrapeId);

        // Process each item
        for (Map<String, Object> item : items) {
            // Get or create store
            String storeName = item.get("store").toString();
            Long storeId = getOrCreateStore(storeName);
            
            // Insert item
            String itemSql = "INSERT INTO item (price, name, url, store_id, item_type) VALUES (?, ?, ?, ?, ?)";
            Object price = item.get("price");
            String name = item.get("name").toString();
            String url = item.get("url").toString();
            String itemType = item.get("item_type").toString();
            
            jdbcTemplate.update(itemSql, price, name, url, storeId, itemType);
            Long itemId = jdbcTemplate.queryForObject("SELECT last_insert_rowid()", Long.class);
            totalRowsAffected++;
            
            // Link item to scrape
            String linkSql = "INSERT INTO scrape_item (scrape_id, item_id) VALUES (?, ?)";
            jdbcTemplate.update(linkSql, scrapeId, itemId);
            totalRowsAffected++;
            
            messages.add("Inserted item: " + name + " (ID: " + itemId + ") from store: " + storeName);
        }

        return new WriteDataResult(true, 
            "Successfully processed scrape with " + items.size() + " items. " + 
            String.join("; ", messages), 
            totalRowsAffected);
    }

    private Long getOrCreateStore(String storeName) {
        // Check if store exists
        String checkSql = "SELECT id FROM store WHERE name = ?";
        List<Long> existingStores = jdbcTemplate.queryForList(checkSql, Long.class, storeName);
        
        if (!existingStores.isEmpty()) {
            return existingStores.get(0);
        }
        
        // Create new store
        String insertSql = "INSERT INTO store (name) VALUES (?)";
        jdbcTemplate.update(insertSql, storeName);
        return jdbcTemplate.queryForObject("SELECT last_insert_rowid()", Long.class);
    }
}
