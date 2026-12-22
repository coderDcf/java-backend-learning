package com.example.lesson01.agent.skill;

import com.example.lesson01.web.ApiNotFoundException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
public class SkillService {
    private final SkillRepository repository;
    private final SkillInvocationService invocationService;

    public SkillService(
            SkillRepository repository,
            SkillInvocationService invocationService
    ) {
        this.repository = repository;
        this.invocationService = invocationService;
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

    @Transactional
    public SkillDetails create(CreateSkillRequest request) {
        String key = request.key().strip();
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
}
