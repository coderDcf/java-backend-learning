package com.example.lesson01.agent.skill;

import com.example.lesson01.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/skills")
public class SkillController {
    private final SkillService service;

    public SkillController(SkillService service) {
        this.service = service;
    }

    @GetMapping(params = "!skillId")
    public ApiResponse<List<SkillDetails>> list() {
        return ApiResponse.success(HttpStatus.OK, "查询成功", service.list());
    }

    @GetMapping(params = "skillId")
    public ApiResponse<SkillDetails> get(@RequestParam long skillId) {
        return ApiResponse.success(HttpStatus.OK, "查询成功", service.get(skillId));
    }

    @GetMapping("/invocations")
    public ApiResponse<List<SkillInvocationDetails>> invocations(@RequestParam long skillId) {
        return ApiResponse.success(HttpStatus.OK, "查询成功", service.invocations(skillId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SkillDetails> create(@Valid @RequestBody CreateSkillRequest request) {
        return ApiResponse.success(HttpStatus.CREATED, "Skill 已创建", service.create(request));
    }

    @PutMapping
    public ApiResponse<SkillDetails> update(
            @RequestParam long skillId,
            @Valid @RequestBody UpdateSkillRequest request
    ) {
        return ApiResponse.success(HttpStatus.OK, "Skill 已更新", service.update(skillId, request));
    }

    @PatchMapping("/status")
    public ApiResponse<SkillDetails> updateStatus(
            @RequestParam long skillId,
            @Valid @RequestBody UpdateSkillStatusRequest request
    ) {
        SkillDetails skill = service.updateStatus(skillId, request.active());
        return ApiResponse.success(HttpStatus.OK, skill.active() ? "Skill 已启用" : "Skill 已停用", skill);
    }

    @DeleteMapping
    public ApiResponse<Void> delete(@RequestParam long skillId) {
        service.delete(skillId);
        return ApiResponse.success(HttpStatus.OK, "Skill 已删除");
    }
}
