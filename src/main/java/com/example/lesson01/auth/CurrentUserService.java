package com.example.lesson01.auth;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService {
    private final AuthProperties properties;
    private final AppUserRepository repository;

    public CurrentUserService(AuthProperties properties, AppUserRepository repository) {
        this.properties = properties;
        this.repository = repository;
    }

    public long requireUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)
                && authentication.getPrincipal() instanceof AppUserPrincipal principal) {
            return principal.id();
        }
        if (!properties.enabled()) {
            return repository.findByUsername(properties.bootstrapAdmin().username())
                    .map(AppUser::id)
                    .orElseThrow(() -> new IllegalStateException("测试管理员账号尚未初始化"));
        }
        throw new IllegalStateException("当前请求缺少登录用户");
    }
}
