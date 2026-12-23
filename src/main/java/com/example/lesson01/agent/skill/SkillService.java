package com.example.lesson01.agent.skill;

import com.example.lesson01.agent.mcp.McpServerRegistry;
import com.example.lesson01.agent.tool.LocalToolRegistry;
import com.example.lesson01.web.ApiNotFoundException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SkillService {
    private final SkillRepository repository;
    private final SkillInvocationService invocationService;
    private final LocalToolRegistry localToolRegistry;
    private final McpServerRegistry mcpServerRegistry;

    public SkillService(
            SkillRepository repository,
            SkillInvocationService invocationService,
            LocalToolRegistry localToolRegistry,
            McpServerRegistry mcpServerRegistry
    ) {
        this.repository = repository;
        this.invocationService = invocationService;
        this.localToolRegistry = localToolRegistry;
        this.mcpServerRegistry = mcpServerRegistry;
    }

    public List<SkillDetails> list() {
        return repository.findAll();
    }

    public SkillDetails get(long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ApiNotFoundException("Skill 不存在: " + id));
    }

    public List<SkillRuntimeConfig> activeForAgent(long agentId) {
        return repository.findActiveByAgentId(agentId);
    }

    public List<SkillInvocationDetails> invocations(long skillId) {
        get(skillId);
        return invocationService.list(skillId);
    }

    public void validateBindingIds(List<Long> skillIds) {
        Set<Long> existingIds = Set.copyOf(repository.existingIds());
        List<Long> unknownIds = skillIds.stream()
                .filter(id -> !existingIds.contains(id))
                .toList();
        if (!unknownIds.isEmpty()) {
            throw new IllegalArgumentException("Skill 不存在: " + unknownIds);
        }
    }

    public void validateAgentBindings(
            List<Long> skillIds,
            List<String> toolNames,
            List<String> mcpServerKeys
    ) {
        validateBindingIds(skillIds);
        Map<Long, SkillRuntimeConfig> skillsById = repository.findByIds(skillIds).stream()
                .collect(Collectors.toMap(SkillRuntimeConfig::id, Function.identity()));
        for (Long skillId : skillIds) {
            SkillRuntimeConfig skill = skillsById.get(skillId);
            if (skill == null) {
                continue;
            }
            List<String> missingTools = skill.requiredToolNames().stream()
                    .filter(toolName -> !toolNames.contains(toolName))
                    .toList();
            if (!missingTools.isEmpty()) {
                throw new IllegalArgumentException(
                        "Skill " + skill.name() + " 缺少必需工具: " + missingTools
                );
            }
            List<String> missingMcpServers = skill.requiredMcpServerKeys().stream()
                    .filter(serverKey -> !mcpServerKeys.contains(serverKey))
                    .toList();
            if (!missingMcpServers.isEmpty()) {
                throw new IllegalArgumentException(
                        "Skill " + skill.name() + " 缺少必需 MCP 服务: " + missingMcpServers
                );
            }
        }
    }

    @Transactional
    public SkillDetails create(CreateSkillRequest request) {
        String key = request.key().strip();
        List<String> intentExamples = normalize(request.intentExamples());
        List<String> requiredToolNames = normalize(request.requiredToolNames());
        List<String> requiredMcpServerKeys = normalize(request.requiredMcpServerKeys());
        validateDependencies(requiredToolNames, requiredMcpServerKeys);
        requireUniqueKey(key, null);
        try {
            long id = repository.insert(
                    key,
                    request.name().strip(),
                    request.description().strip(),
                    request.instructions().strip(),
                    request.priority(),
                    request.active()
            );
            repository.replaceRelations(id, intentExamples, requiredToolNames, requiredMcpServerKeys);
            return get(id);
        }
        catch (DuplicateKeyException exception) {
            throw new IllegalArgumentException("Skill 标识已存在: " + key);
        }
    }

    @Transactional
    public SkillDetails update(long id, UpdateSkillRequest request) {
        get(id);
        String key = request.key().strip();
        List<String> intentExamples = normalize(request.intentExamples());
        List<String> requiredToolNames = normalize(request.requiredToolNames());
        List<String> requiredMcpServerKeys = normalize(request.requiredMcpServerKeys());
        validateDependencies(requiredToolNames, requiredMcpServerKeys);
        validateExistingAgentBindings(id, requiredToolNames, requiredMcpServerKeys);
        requireUniqueKey(key, id);
        try {
            repository.update(
                    id,
                    key,
                    request.name().strip(),
                    request.description().strip(),
                    request.instructions().strip(),
                    request.priority(),
                    request.active()
            );
            repository.replaceRelations(id, intentExamples, requiredToolNames, requiredMcpServerKeys);
            return get(id);
        }
        catch (DuplicateKeyException exception) {
            throw new IllegalArgumentException("Skill 标识已存在: " + key);
        }
    }

    @Transactional
    public SkillDetails updateStatus(long id, boolean active) {
        get(id);
        repository.updateStatus(id, active);
        return get(id);
    }

    @Transactional
    public void delete(long id) {
        SkillDetails skill = get(id);
        if (skill.agentCount() > 0) {
            throw new IllegalStateException("Skill 已绑定 Agent，请先解除绑定");
        }
        if (skill.invocationCount() > 0) {
            throw new IllegalStateException("Skill 已有调用记录，不能删除");
        }
        repository.delete(id);
    }

    private void requireUniqueKey(String key, Long excludedId) {
        if (repository.keyExists(key, excludedId)) {
            throw new IllegalArgumentException("Skill 标识已存在: " + key);
        }
    }

    private void validateDependencies(
            List<String> requiredToolNames,
            List<String> requiredMcpServerKeys
    ) {
        Set<String> availableTools = localToolRegistry.definitions().stream()
                .map(definition -> definition.name())
                .collect(Collectors.toSet());
        List<String> unknownTools = requiredToolNames.stream()
                .filter(toolName -> !availableTools.contains(toolName))
                .toList();
        if (!unknownTools.isEmpty()) {
            throw new IllegalArgumentException("Skill 依赖的工具不存在: " + unknownTools);
        }
        mcpServerRegistry.validateServerKeys(requiredMcpServerKeys);
    }

    private void validateExistingAgentBindings(
            long skillId,
            List<String> requiredToolNames,
            List<String> requiredMcpServerKeys
    ) {
        for (String toolName : requiredToolNames) {
            List<String> agents = repository.findBoundAgentsMissingTool(skillId, toolName);
            if (!agents.isEmpty()) {
                throw new IllegalStateException(
                        "以下 Agent 尚未绑定 Skill 必需工具 " + toolName + ": " + agents
                );
            }
        }
        for (String serverKey : requiredMcpServerKeys) {
            List<String> agents = repository.findBoundAgentsMissingMcpServer(skillId, serverKey);
            if (!agents.isEmpty()) {
                throw new IllegalStateException(
                        "以下 Agent 尚未绑定 Skill 必需 MCP 服务 " + serverKey + ": " + agents
                );
            }
        }
    }

    private List<String> normalize(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(String::strip)
                .distinct()
                .toList();
    }
}
