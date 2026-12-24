package com.example.shop.notification.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Service;

import com.example.shop.notification.events.AccountEmailEvent;
import com.example.shop.notification.events.OrderStatusEvent;
import com.example.shop.notification.model.Notification;

/**
 * Emails customers about their orders and their account, over SMTP. The mail server's password is
 * a secret served from Vault (secret/notification-service) via the Config Server. The last emails
 * are also kept in memory for the Messages page, so this service has no repository.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private final Deque<Notification> sent = new ConcurrentLinkedDeque<>();

    private final MailSender mailSender;
    private final String sender;
    private final String shopUrl;

    public NotificationService(MailSender mailSender, @Value("${notification.sender}") String sender,
                               @Value("${notification.shop-url}") String shopUrl) {
        this.mailSender = mailSender;
        this.sender = sender;
        this.shopUrl = shopUrl;
    }

    public void notifyCustomer(OrderStatusEvent event) {
        String subject = "Order #" + event.orderId() + " " + event.status().toLowerCase();
        String body = "CONFIRMED".equals(event.status())
                ? "Thanks! Your order total is " + event.total() + "."
                : "Sorry, we could not fulfil your order: " + event.reason();
        send(event.customerEmail(), subject, body);
        remember(event.customerEmail(), subject, body);
    }

    /**
     * Sends a link that lets its reader into the account, so the link must not show up anywhere
     * else: not in the log, and not on the Messages page.
     */
    public void sendAccountEmail(AccountEmailEvent event) {
        String subject;
        String page;
        String text;
        switch (event.purpose()) {
            case "VERIFY_EMAIL" -> {
                subject = "Confirm your email address";
                page = "/verify-email";
                text = """
                        Welcome to Deskside! Open this link to confirm your email address:

                        %s

                        It works for %s. If you did not sign up, ignore this email.""";
            }
            case "RESET_PASSWORD" -> {
                subject = "Choose a new password";
                page = "/reset-password";
                text = """
                        Someone asked for a new password for your Deskside account. Open this link to choose one:

                        %s

                        It works once, for %s. If it wasn't you, ignore this email and nothing changes.""";
            }
            default -> throw new IllegalArgumentException("Unknown purpose " + event.purpose());
        }
        String validity = event.validHours() == 1 ? "1 hour" : event.validHours() + " hours";
        // The token comes after a #, which browsers never send to a server, so it stays out of access logs.
        String link = shopUrl + page + "#" + event.token();
        send(event.email(), subject, text.formatted(link, validity));
        remember(event.email(), subject, text.formatted("(link hidden)", validity));
    }

    private void send(String to, String subject, String body) {
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(sender);
        mail.setTo(to);
        mail.setSubject(subject);
        mail.setText(body);
        mailSender.send(mail);
        log.info("Mail sent to {}: {}", to, subject);
    }

    private void remember(String to, String subject, String body) {
        // owasp-ignore-next-line A01:2021-004 -- an in-memory list, only admins can read it
        sent.addFirst(new Notification(to, subject, body, Instant.now()));
        while (sent.size() > 50) {
            // owasp-ignore-next-line A01:2021-004 -- an in-memory list, only admins can read it
            sent.removeLast();
        }
    }

    /** The last 50 e-mails, newest first. */
    public List<Notification> recent() {
        return Collections.unmodifiableList(new ArrayList<>(sent));
    }
}
