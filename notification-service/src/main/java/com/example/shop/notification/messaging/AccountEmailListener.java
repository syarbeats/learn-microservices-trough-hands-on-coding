package com.example.shop.notification.messaging;

import java.util.function.Consumer;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.shop.notification.events.AccountEmailEvent;
import com.example.shop.notification.service.NotificationService;

/** Binds to {@code accountEmail-in-0} (account.email exchange). See config-repo/notification-service.yml. */
@Configuration
public class AccountEmailListener {

    @Bean
    public Consumer<AccountEmailEvent> accountEmail(NotificationService notificationService) {
        return notificationService::sendAccountEmail;
    }
}
