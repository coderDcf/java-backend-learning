package com.example.lesson01.database;

import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.example.lesson01.database.DatabaseSchemaModels.CatalogSummary;
import static com.example.lesson01.database.DatabaseSchemaModels.ColumnDetails;
import static com.example.lesson01.database.DatabaseSchemaModels.ForeignKeyDetails;
import static com.example.lesson01.database.DatabaseSchemaModels.IndexDetails;
import static com.example.lesson01.database.DatabaseSchemaModels.PrimaryKeyDetails;
import static com.example.lesson01.database.DatabaseSchemaModels.TableDetails;
import static com.example.lesson01.database.DatabaseSchemaModels.TableSummary;

@Service
public class DatabaseSchemaService {
    private static final Set<String> SYSTEM_CATALOGS = Set.of(
            "information_schema", "mysql", "performance_schema", "sys"
    );
    private static final Set<String> SYSTEM_SCHEMAS = Set.of(
            "information_schema", "pg_catalog", "sys", "system_lobs"
    );

    private final DataSource dataSource;

    public DatabaseSchemaService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public List<CatalogSummary> listCatalogs(boolean includeSystem) {
        try (Connection connection = dataSource.getConnection()) {
            return listCatalogs(connection, includeSystem);
        }
        catch (SQLException exception) {
            throw metadataFailure(exception);
        }
    }

    public List<TableSummary> listTables(String catalog, String schema) {
        try (Connection connection = dataSource.getConnection()) {
            requireCatalog(connection, catalog, schema);
            return readTables(connection.getMetaData(), catalog, schema);
        }
        catch (SQLException exception) {
            throw metadataFailure(exception);
        }
    }

    public TableDetails getTable(String catalog, String schema, String tableName) {
        if (tableName == null || tableName.isBlank()) {
            throw new IllegalArgumentException("数据表名称不能为空");
        }

        try (Connection connection = dataSource.getConnection()) {
            requireCatalog(connection, catalog, schema);
            DatabaseMetaData metadata = connection.getMetaData();
            TableSummary table = readTables(metadata, catalog, schema).stream()
                    .filter(candidate -> candidate.name().equals(tableName))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("数据表不存在或当前账号无权访问"));

            return new TableDetails(
                    catalog,
                    schema,
                    table.name(),
                    table.type(),
                    table.remarks(),
                    readColumns(metadata, catalog, schema, tableName),
                    readPrimaryKeys(metadata, catalog, schema, tableName),
                    readIndexes(metadata, catalog, schema, tableName),
                    readForeignKeys(metadata, catalog, schema, tableName)
            );
        }
        catch (SQLException exception) {
            throw metadataFailure(exception);
        }
    }

    private List<CatalogSummary> listCatalogs(Connection connection, boolean includeSystem)
            throws SQLException {
        DatabaseMetaData metadata = connection.getMetaData();
        List<Namespace> namespaces = readNamespaces(connection, metadata);
        List<CatalogSummary> catalogs = new ArrayList<>();

        for (Namespace namespace : namespaces) {
            boolean system = isSystem(namespace.catalog(), namespace.schema());
            if (!includeSystem && system) {
                continue;
            }
            catalogs.add(new CatalogSummary(
                    namespace.catalog(),
                    namespace.schema(),
                    displayName(namespace.catalog(), namespace.schema()),
                    readTables(metadata, namespace.catalog(), namespace.schema()).size(),
                    system
            ));
        }

        catalogs.sort(Comparator
                .comparing(CatalogSummary::system)
                .thenComparing(CatalogSummary::displayName, String.CASE_INSENSITIVE_ORDER));
        return catalogs;
    }

    private List<Namespace> readNamespaces(Connection connection, DatabaseMetaData metadata)
            throws SQLException {
        String product = metadata.getDatabaseProductName().toLowerCase(Locale.ROOT);
        LinkedHashSet<String> catalogNames = new LinkedHashSet<>();
        try (ResultSet resultSet = metadata.getCatalogs()) {
            while (resultSet.next()) {
                catalogNames.add(blankToNull(resultSet.getString("TABLE_CAT")));
            }
        }
        catalogNames.remove(null);
        if (catalogNames.isEmpty()) {
            catalogNames.add(blankToNull(connection.getCatalog()));
        }

        List<Namespace> namespaces = new ArrayList<>();
        if (product.contains("mysql") || product.contains("mariadb")) {
            for (String catalog : catalogNames) {
                namespaces.add(new Namespace(catalog, null));
            }
            return namespaces;
        }

        for (String catalog : catalogNames) {
            List<String> schemas = readSchemas(metadata, catalog);
            if (schemas.isEmpty()) {
                namespaces.add(new Namespace(catalog, null));
            }
            else {
                schemas.forEach(schema -> namespaces.add(new Namespace(catalog, schema)));
            }
        }

        if (namespaces.isEmpty()) {
            List<String> schemas = readSchemas(metadata, null);
            if (schemas.isEmpty()) {
                namespaces.add(new Namespace(null, blankToNull(connection.getSchema())));
            }
            else {
                schemas.forEach(schema -> namespaces.add(new Namespace(null, schema)));
            }
        }
        return namespaces.stream().distinct().toList();
    }

    private List<String> readSchemas(DatabaseMetaData metadata, String catalog) throws SQLException {
        List<String> schemas = new ArrayList<>();
        try (ResultSet resultSet = metadata.getSchemas(catalog, "%")) {
            while (resultSet.next()) {
                String schema = blankToNull(resultSet.getString("TABLE_SCHEM"));
                if (schema != null) {
                    schemas.add(schema);
                }
            }
        }
        return schemas;
    }

    private List<TableSummary> readTables(DatabaseMetaData metadata, String catalog, String schema)
            throws SQLException {
        List<TableSummary> tables = new ArrayList<>();
        try (ResultSet resultSet = metadata.getTables(catalog, schema, "%", null)) {
            while (resultSet.next()) {
                String type = blankToNull(resultSet.getString("TABLE_TYPE"));
                if (!isBrowsableTableType(type)) {
                    continue;
                }
                tables.add(new TableSummary(
                        resultSet.getString("TABLE_NAME"),
                        type,
                        blankToNull(resultSet.getString("REMARKS"))
                ));
            }
        }
        tables.sort(Comparator.comparing(TableSummary::name, String.CASE_INSENSITIVE_ORDER));
        return tables;
    }

    private List<ColumnDetails> readColumns(
            DatabaseMetaData metadata,
            String catalog,
            String schema,
            String tableName
    ) throws SQLException {
        List<ColumnDetails> columns = new ArrayList<>();
        try (ResultSet resultSet = metadata.getColumns(
                catalog,
                schema,
                escapePattern(metadata, tableName),
                "%"
        )) {
            while (resultSet.next()) {
                columns.add(new ColumnDetails(
                        resultSet.getString("COLUMN_NAME"),
                        resultSet.getString("TYPE_NAME"),
                        resultSet.getInt("DATA_TYPE"),
                        nullableInteger(resultSet, "COLUMN_SIZE"),
                        nullableInteger(resultSet, "DECIMAL_DIGITS"),
                        resultSet.getInt("NULLABLE") == DatabaseMetaData.columnNullable,
                        blankToNull(resultSet.getString("COLUMN_DEF")),
                        "YES".equalsIgnoreCase(resultSet.getString("IS_AUTOINCREMENT")),
                        resultSet.getInt("ORDINAL_POSITION"),
                        blankToNull(resultSet.getString("REMARKS"))
                ));
            }
        }
        columns.sort(Comparator.comparingInt(ColumnDetails::ordinalPosition));
        return columns;
    }

    private List<PrimaryKeyDetails> readPrimaryKeys(
            DatabaseMetaData metadata,
            String catalog,
            String schema,
            String tableName
    ) throws SQLException {
        List<PrimaryKeyDetails> keys = new ArrayList<>();
        try (ResultSet resultSet = metadata.getPrimaryKeys(catalog, schema, tableName)) {
            while (resultSet.next()) {
                keys.add(new PrimaryKeyDetails(
                        blankToNull(resultSet.getString("PK_NAME")),
                        resultSet.getString("COLUMN_NAME"),
                        resultSet.getInt("KEY_SEQ")
                ));
            }
        }
        keys.sort(Comparator.comparingInt(PrimaryKeyDetails::keySequence));
        return keys;
    }

    private List<IndexDetails> readIndexes(
            DatabaseMetaData metadata,
            String catalog,
            String schema,
            String tableName
    ) throws SQLException {
        Map<String, IndexAccumulator> indexes = new LinkedHashMap<>();
        try (ResultSet resultSet = metadata.getIndexInfo(catalog, schema, tableName, false, false)) {
            while (resultSet.next()) {
                short indexType = resultSet.getShort("TYPE");
                String name = blankToNull(resultSet.getString("INDEX_NAME"));
                String column = blankToNull(resultSet.getString("COLUMN_NAME"));
                if (indexType == DatabaseMetaData.tableIndexStatistic || name == null) {
                    continue;
                }
                IndexAccumulator accumulator = indexes.computeIfAbsent(
                        name,
                        ignored -> new IndexAccumulator(
                                name,
                                !resultSetBoolean(resultSet, "NON_UNIQUE"),
                                indexTypeName(indexType)
                        )
                );
                if (column != null) {
                    accumulator.columns().add(column);
                }
            }
        }
        return indexes.values().stream()
                .map(index -> new IndexDetails(
                        index.name(),
                        index.unique(),
                        index.type(),
                        List.copyOf(index.columns())
                ))
                .toList();
    }

    private List<ForeignKeyDetails> readForeignKeys(
            DatabaseMetaData metadata,
            String catalog,
            String schema,
            String tableName
    ) throws SQLException {
        List<ForeignKeyDetails> foreignKeys = new ArrayList<>();
        try (ResultSet resultSet = metadata.getImportedKeys(catalog, schema, tableName)) {
            while (resultSet.next()) {
                foreignKeys.add(new ForeignKeyDetails(
                        blankToNull(resultSet.getString("FK_NAME")),
                        resultSet.getString("FKCOLUMN_NAME"),
                        blankToNull(resultSet.getString("PKTABLE_CAT")),
                        blankToNull(resultSet.getString("PKTABLE_SCHEM")),
                        resultSet.getString("PKTABLE_NAME"),
                        resultSet.getString("PKCOLUMN_NAME"),
                        resultSet.getInt("KEY_SEQ"),
                        ruleName(resultSet.getShort("UPDATE_RULE")),
                        ruleName(resultSet.getShort("DELETE_RULE"))
                ));
            }
        }
        foreignKeys.sort(Comparator
                .comparing((ForeignKeyDetails key) -> key.name() == null ? "" : key.name())
                .thenComparingInt(ForeignKeyDetails::keySequence));
        return foreignKeys;
    }

    private void requireCatalog(Connection connection, String catalog, String schema) throws SQLException {
        boolean exists = listCatalogs(connection, true).stream()
                .anyMatch(candidate -> same(candidate.catalog(), catalog) && same(candidate.schema(), schema));
        if (!exists) {
            throw new IllegalArgumentException("数据库不存在或当前账号无权访问");
        }
    }

    private boolean same(String left, String right) {
        return left == null ? right == null : left.equals(right);
    }

    private boolean isSystem(String catalog, String schema) {
        return catalog != null && SYSTEM_CATALOGS.contains(catalog.toLowerCase(Locale.ROOT))
                || schema != null && SYSTEM_SCHEMAS.contains(schema.toLowerCase(Locale.ROOT));
    }

    private boolean isBrowsableTableType(String type) {
        if (type == null) {
            return false;
        }
        String normalized = type.toUpperCase(Locale.ROOT);
        return !normalized.contains("SYSTEM")
                && (normalized.contains("TABLE") || normalized.contains("VIEW"));
    }

    private String displayName(String catalog, String schema) {
        if (catalog != null && schema != null && !catalog.equalsIgnoreCase(schema)) {
            return catalog + " / " + schema;
        }
        if (catalog != null) {
            return catalog;
        }
        return schema == null ? "默认数据库" : schema;
    }

    private Integer nullableInteger(ResultSet resultSet, String column) throws SQLException {
        int value = resultSet.getInt(column);
        return resultSet.wasNull() ? null : value;
    }

    private boolean resultSetBoolean(ResultSet resultSet, String column) {
        try {
            return resultSet.getBoolean(column);
        }
        catch (SQLException exception) {
            throw metadataFailure(exception);
        }
    }

    private String indexTypeName(short type) {
        return switch (type) {
            case DatabaseMetaData.tableIndexClustered -> "CLUSTERED";
            case DatabaseMetaData.tableIndexHashed -> "HASHED";
            case DatabaseMetaData.tableIndexOther -> "OTHER";
            default -> "UNKNOWN";
        };
    }

    private String ruleName(short rule) {
        return switch (rule) {
            case DatabaseMetaData.importedKeyCascade -> "CASCADE";
            case DatabaseMetaData.importedKeyRestrict -> "RESTRICT";
            case DatabaseMetaData.importedKeySetNull -> "SET NULL";
            case DatabaseMetaData.importedKeyNoAction -> "NO ACTION";
            case DatabaseMetaData.importedKeySetDefault -> "SET DEFAULT";
            default -> "UNKNOWN";
        };
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private String escapePattern(DatabaseMetaData metadata, String value) throws SQLException {
        String escape = metadata.getSearchStringEscape();
        if (escape == null || escape.isEmpty()) {
            return value;
        }
        return value
                .replace(escape, escape + escape)
                .replace("_", escape + "_")
                .replace("%", escape + "%");
    }

    private IllegalStateException metadataFailure(SQLException exception) {
        return new IllegalStateException("读取数据库结构失败", exception);
    }

    private record Namespace(String catalog, String schema) {
    }

    private record IndexAccumulator(String name, boolean unique, String type, List<String> columns) {
        private IndexAccumulator(String name, boolean unique, String type) {
            this(name, unique, type, new ArrayList<>());
        }
    }
}
