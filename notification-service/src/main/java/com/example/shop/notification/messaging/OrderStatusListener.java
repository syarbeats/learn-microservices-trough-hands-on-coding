package com.example.shop.notification.messaging;

import java.util.function.Consumer;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.shop.notification.events.OrderStatusEvent;
import com.example.shop.notification.service.NotificationService;

/** Binds to {@code orderStatus-in-0} (order.status exchange). See config-repo/notification-service.yml. */
@Configuration
public class OrderStatusListener {

    @Bean
    public Consumer<OrderStatusEvent> orderStatus(NotificationService notificationService) {
        return notificationService::notifyCustomer;
    }
}
