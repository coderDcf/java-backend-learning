package com.example.lesson01.database;

import java.util.List;

public final class DatabaseSchemaModels {
    private DatabaseSchemaModels() {
    }

    public record CatalogSummary(
            String catalog,
            String schema,
            String displayName,
            int tableCount,
            boolean system
    ) {
    }

    public record TableSummary(
            String name,
            String type,
            String remarks
    ) {
    }

    public record ColumnDetails(
            String name,
            String typeName,
            int jdbcType,
            Integer size,
            Integer decimalDigits,
            boolean nullable,
            String defaultValue,
            boolean autoIncrement,
            int ordinalPosition,
            String remarks
    ) {
    }

    public record PrimaryKeyDetails(
            String name,
            String columnName,
            int keySequence
    ) {
    }

    public record IndexDetails(
            String name,
            boolean unique,
            String type,
            List<String> columns
    ) {
    }

    public record ForeignKeyDetails(
            String name,
            String columnName,
            String referencedCatalog,
            String referencedSchema,
            String referencedTable,
            String referencedColumn,
            int keySequence,
            String updateRule,
            String deleteRule
    ) {
    }

    public record TableDetails(
            String catalog,
            String schema,
            String name,
            String type,
            String remarks,
            List<ColumnDetails> columns,
            List<PrimaryKeyDetails> primaryKeys,
            List<IndexDetails> indexes,
            List<ForeignKeyDetails> foreignKeys
    ) {
    }
}
