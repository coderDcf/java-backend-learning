package com.example.lesson01.agent.management;

import com.example.lesson01.web.ApiNotFoundException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AgentManagementService {
    private static final String DEFAULT_AGENT_SLUG = "java-learning-assistant";

    private final AgentRepository repository;

    public AgentManagementService(AgentRepository repository) {
        this.repository = repository;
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
        requireUniqueSlug(slug, null);
        try {
            long id = repository.insert(
                    slug,
                    request.name().strip(),
                    normalizeNullable(request.description()),
                    request.systemPrompt().strip(),
                    request.modelName().strip(),
                    request.active()
            );
            return get(id);
        }
        catch (DuplicateKeyException exception) {
            throw new IllegalArgumentException("Agent 标识已存在: " + slug);
        }
    }

    @Transactional
    public AgentDetails update(long id, UpdateAgentRequest request) {
        get(id);
        String slug = request.slug().strip();
        requireUniqueSlug(slug, id);
        try {
            repository.update(
                    id,
                    slug,
                    request.name().strip(),
                    normalizeNullable(request.description()),
                    request.systemPrompt().strip(),
                    request.modelName().strip(),
                    request.active()
            );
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
}
