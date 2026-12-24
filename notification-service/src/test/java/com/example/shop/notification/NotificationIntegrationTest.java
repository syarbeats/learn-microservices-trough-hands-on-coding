package com.example.shop.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cloud.stream.binder.test.EnableTestBinder;
import org.springframework.cloud.stream.binder.test.InputDestination;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.shop.notification.events.AccountEmailEvent;
import com.example.shop.notification.events.OrderStatusEvent;

/** order.status message in (test binder instead of RabbitMQ), notification visible over REST. */
@SpringBootTest
@AutoConfigureMockMvc
@EnableTestBinder
@ActiveProfiles("test")
class NotificationIntegrationTest {

    @Autowired
    InputDestination input;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JavaMailSender mailServer;

    @Test
    void confirmedOrderProducesAThankYouMail() throws Exception {
        input.send(MessageBuilder.withPayload(
                new OrderStatusEvent(7L, "ana@example.com", "CONFIRMED", null, new BigDecimal("209.30"))).build(),
                "order.status");

        mvc.perform(get("/notifications").header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].to").value("ana@example.com"))
                .andExpect(jsonPath("$[0].subject").value("Order #7 confirmed"))
                .andExpect(jsonPath("$[0].body").value(containsString("209.30")));

        SimpleMailMessage mail = lastMail();
        assertThat(mail.getTo()).containsExactly("ana@example.com");
        assertThat(mail.getFrom()).isEqualTo("Deskside <shop@example.com>");
        assertThat(mail.getSubject()).isEqualTo("Order #7 confirmed");
        assertThat(mail.getText()).contains("209.30");
    }

    @Test
    void rejectedOrderExplainsWhy() throws Exception {
        input.send(MessageBuilder.withPayload(
                new OrderStatusEvent(8L, "bo@example.com", "REJECTED", "Insufficient stock for product 4",
                        new BigDecimal("595.00"))).build(),
                "order.status");

        mvc.perform(get("/notifications").header("X-User-Role", "ADMIN"))
                .andExpect(jsonPath("$[0].subject").value("Order #8 rejected"))
                .andExpect(jsonPath("$[0].body").value(containsString("Insufficient stock")));
    }

    @Test
    void sendsTheVerificationLinkButNeverShowsIt() throws Exception {
        input.send(MessageBuilder.withPayload(
                new AccountEmailEvent("VERIFY_EMAIL", "cara@example.com", "s3cret-token", 24)).build(), "account.email");

        assertThat(lastMail().getTo()).containsExactly("cara@example.com");
        assertThat(lastMail().getText())
                .contains("http://localhost:5173/verify-email#s3cret-token\n").contains("24 hours");
        mvc.perform(get("/notifications").header("X-User-Role", "ADMIN"))
                .andExpect(jsonPath("$[0].subject").value("Confirm your email address"))
                .andExpect(content().string(not(containsString("s3cret-token"))));
    }

    @Test
    void sendsThePasswordResetLinkButNeverShowsIt() throws Exception {
        input.send(MessageBuilder.withPayload(
                new AccountEmailEvent("RESET_PASSWORD", "cara@example.com", "s3cret-token", 1)).build(), "account.email");

        assertThat(lastMail().getText())
                .contains("http://localhost:5173/reset-password#s3cret-token\n").contains("1 hour.");
        mvc.perform(get("/notifications").header("X-User-Role", "ADMIN"))
                .andExpect(jsonPath("$[0].subject").value("Choose a new password"))
                .andExpect(content().string(not(containsString("s3cret-token"))));
    }

    private SimpleMailMessage lastMail() {
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailServer).send(mail.capture());
        return mail.getValue();
    }

    @Test
    void onlyAdminsReadTheMessages() throws Exception {
        mvc.perform(get("/notifications")).andExpect(status().isForbidden());
        mvc.perform(get("/notifications").header("X-User-Role", "CUSTOMER")).andExpect(status().isForbidden());
    }

    @Test
    void servesApiDocsAndSwaggerUi() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Notification Service"))
                .andExpect(jsonPath("$.servers[0].url").value("http://localhost"))
                .andExpect(jsonPath("$.paths['/notifications'].get.summary").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void apiDocsUseTheGatewayPrefixWhenForwarded() throws Exception {
        mvc.perform(get("/v3/api-docs").header("X-Api-Prefix", "/api"))
                .andExpect(jsonPath("$.servers[0].url").value("/api"));
    }
}
