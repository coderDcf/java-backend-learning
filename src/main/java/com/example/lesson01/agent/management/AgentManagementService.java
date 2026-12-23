package com.example.lesson01.agent.management;

import com.example.lesson01.web.ApiNotFoundException;
import com.example.lesson01.agent.tool.LocalToolRegistry;
import com.example.lesson01.agent.skill.SkillService;
import com.example.lesson01.agent.mcp.McpServerRegistry;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
public class AgentManagementService {
    private static final String DEFAULT_AGENT_SLUG = "java-learning-assistant";

    private final AgentRepository repository;
    private final LocalToolRegistry localToolRegistry;
    private final SkillService skillService;
    private final McpServerRegistry mcpServerRegistry;

    public AgentManagementService(
            AgentRepository repository,
            LocalToolRegistry localToolRegistry,
            SkillService skillService,
            McpServerRegistry mcpServerRegistry
    ) {
        this.repository = repository;
        this.localToolRegistry = localToolRegistry;
        this.skillService = skillService;
        this.mcpServerRegistry = mcpServerRegistry;
    }

    public List<AgentDetails> list() {
        return repository.findAll();
    }

    public AgentDetails get(long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ApiNotFoundException("Agent 不存在: " + id));
    }

    @Transactional
    public AgentDetails create(CreateAgentRequest request) {
        String slug = request.slug().strip();
        List<Long> knowledgeBaseIds = normalizeKnowledgeBaseIds(request.knowledgeBaseIds());
        List<String> toolNames = normalizeToolNames(request.toolNames());
        List<String> mcpServerKeys = normalizeStrings(request.mcpServerKeys());
        List<Long> skillIds = normalizeIds(request.skillIds());
        validateBindings(knowledgeBaseIds, toolNames, mcpServerKeys, skillIds);
        requireUniqueSlug(slug, null);
        try {
            long id = repository.insert(
                    slug,
                    request.name().strip(),
                    normalizeNullable(request.description()),
                    request.systemPrompt().strip(),
                    request.modelName().strip(),
                    request.ragContextTokenBudget() == null
                            ? AgentRagSettings.DEFAULT_CONTEXT_TOKEN_BUDGET
                            : request.ragContextTokenBudget(),
                    request.active()
            );
            repository.replaceBindings(id, knowledgeBaseIds, toolNames, mcpServerKeys, skillIds);
            return get(id);
        }
        catch (DuplicateKeyException exception) {
            throw new IllegalArgumentException("Agent 标识已存在: " + slug);
        }
    }

    @Transactional
    public AgentDetails update(long id, UpdateAgentRequest request) {
        AgentDetails existing = get(id);
        String slug = request.slug().strip();
        List<Long> knowledgeBaseIds = normalizeKnowledgeBaseIds(request.knowledgeBaseIds());
        List<String> toolNames = normalizeToolNames(request.toolNames());
        List<String> mcpServerKeys = normalizeStrings(request.mcpServerKeys());
        List<Long> skillIds = normalizeIds(request.skillIds());
        validateBindings(knowledgeBaseIds, toolNames, mcpServerKeys, skillIds);
        requireUniqueSlug(slug, id);
        try {
            repository.update(
                    id,
                    slug,
                    request.name().strip(),
                    normalizeNullable(request.description()),
                    request.systemPrompt().strip(),
                    request.modelName().strip(),
                    request.ragContextTokenBudget() == null
                            ? existing.ragContextTokenBudget()
                            : request.ragContextTokenBudget(),
                    request.active()
            );
            repository.replaceBindings(id, knowledgeBaseIds, toolNames, mcpServerKeys, skillIds);
            return get(id);
        }
        catch (DuplicateKeyException exception) {
            throw new IllegalArgumentException("Agent 标识已存在: " + slug);
        }
    }

    @Transactional
    public AgentDetails updateStatus(long id, boolean active) {
        get(id);
        repository.updateStatus(id, active);
        return get(id);
    }

    @Transactional
    public void delete(long id) {
        AgentDetails agent = get(id);
        if (DEFAULT_AGENT_SLUG.equals(agent.slug())) {
            throw new IllegalStateException("默认 Agent 正在承载聊天服务，暂时不能删除");
        }
        if (repository.countReferences(id) > 0) {
            throw new IllegalStateException("Agent 已有关联会话或能力配置，请先停用并清理关联数据");
        }
        repository.delete(id);
    }

    private void requireUniqueSlug(String slug, Long excludedId) {
        if (repository.slugExists(slug, excludedId)) {
            throw new IllegalArgumentException("Agent 标识已存在: " + slug);
        }
    }

    private String normalizeNullable(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }

    private List<Long> normalizeKnowledgeBaseIds(List<Long> values) {
        return normalizeIds(values);
    }

    private List<Long> normalizeIds(List<Long> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream().filter(value -> value != null).distinct().toList();
    }

    private List<String> normalizeToolNames(List<String> values) {
        return normalizeStrings(values);
    }

    private List<String> normalizeStrings(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(String::strip)
                .distinct()
                .toList();
    }

    private void validateBindings(
            List<Long> knowledgeBaseIds,
            List<String> toolNames,
            List<String> mcpServerKeys,
            List<Long> skillIds
    ) {
        Set<Long> availableKnowledgeBaseIds = Set.copyOf(repository.activeKnowledgeBaseIds());
        List<Long> unknownKnowledgeBases = knowledgeBaseIds.stream()
                .filter(id -> !availableKnowledgeBaseIds.contains(id))
                .toList();
        if (!unknownKnowledgeBases.isEmpty()) {
            throw new IllegalArgumentException("知识库不存在或已停用: " + unknownKnowledgeBases);
        }

        Set<String> availableToolNames = localToolRegistry.definitions().stream()
                .map(definition -> definition.name())
                .collect(java.util.stream.Collectors.toSet());
        List<String> unknownTools = toolNames.stream()
                .filter(name -> !availableToolNames.contains(name))
                .toList();
        if (!unknownTools.isEmpty()) {
            throw new IllegalArgumentException("工具不存在: " + unknownTools);
        }
        mcpServerRegistry.validateServerKeys(mcpServerKeys);
        skillService.validateAgentBindings(skillIds, toolNames, mcpServerKeys);
    }
}
