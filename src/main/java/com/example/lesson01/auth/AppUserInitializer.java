package com.example.lesson01.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AppUserInitializer implements ApplicationRunner {
    private static final Logger LOGGER = LoggerFactory.getLogger(AppUserInitializer.class);

    private final AppUserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties properties;

    public AppUserInitializer(
            AppUserRepository repository,
            PasswordEncoder passwordEncoder,
            AuthProperties properties
    ) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (repository.count() == 0) {
            create(properties.bootstrapAdmin(), "ADMIN");
            create(properties.bootstrapUser(), "USER");
            LOGGER.warn("已创建初始登录账号，请通过 APP_ADMIN_PASSWORD 和 APP_USER_PASSWORD 修改默认密码");
        }
        repository.findByUsername(properties.bootstrapAdmin().username())
                .ifPresent(admin -> repository.assignUnownedChatConversations(admin.id()));
    }

    private void create(AuthProperties.BootstrapUser user, String role) {
        repository.create(
                user.username().strip(),
                passwordEncoder.encode(user.password()),
                user.displayName().strip(),
                role
        );
    }
}
