package com.example.lesson01.database;

import com.example.lesson01.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.example.lesson01.database.DatabaseSchemaModels.CatalogSummary;
import static com.example.lesson01.database.DatabaseSchemaModels.TableDetails;
import static com.example.lesson01.database.DatabaseSchemaModels.TableSummary;

@RestController
@RequestMapping("/api/database")
public class DatabaseSchemaController {
    private final DatabaseSchemaService databaseSchemaService;

    public DatabaseSchemaController(DatabaseSchemaService databaseSchemaService) {
        this.databaseSchemaService = databaseSchemaService;
    }

    @GetMapping("/catalogs")
    public ApiResponse<List<CatalogSummary>> listCatalogs(
            @RequestParam(defaultValue = "false") boolean includeSystem
    ) {
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                databaseSchemaService.listCatalogs(includeSystem)
        );
    }

    @GetMapping("/tables")
    public ApiResponse<List<TableSummary>> listTables(
            @RequestParam(required = false) String catalog,
            @RequestParam(required = false) String schema
    ) {
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                databaseSchemaService.listTables(catalog, schema)
        );
    }

    @GetMapping("/table")
    public ApiResponse<TableDetails> getTable(
            @RequestParam(required = false) String catalog,
            @RequestParam(required = false) String schema,
            @RequestParam String name
    ) {
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                databaseSchemaService.getTable(catalog, schema, name)
        );
    }
}
