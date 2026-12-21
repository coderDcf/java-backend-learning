package com.example.lesson01.database;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DatabaseSchemaControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DatabaseSchemaService databaseSchemaService;

    @Test
    void shouldBrowseCurrentDatabaseStructure() throws Exception {
        DatabaseSchemaModels.CatalogSummary catalog = databaseSchemaService.listCatalogs(false)
                .stream()
                .filter(candidate -> candidate.tableCount() > 0)
                .findFirst()
                .orElseThrow();

        mockMvc.perform(get("/api/database/catalogs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[*].displayName", hasItem(catalog.displayName())));

        mockMvc.perform(get("/api/database/tables")
                        .param("catalog", catalog.catalog())
                        .param("schema", catalog.schema()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].name", hasItem("conversation")));

        mockMvc.perform(get("/api/database/table")
                        .param("catalog", catalog.catalog())
                        .param("schema", catalog.schema())
                        .param("name", "conversation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("conversation"))
                .andExpect(jsonPath("$.data.columns[*].name", hasItem("id")))
                .andExpect(jsonPath("$.data.primaryKeys[*].columnName", hasItem("id")));
    }
}
