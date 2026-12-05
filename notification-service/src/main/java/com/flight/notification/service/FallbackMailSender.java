package com.flight.notification.service;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.util.Properties;

/**
 * A second Gmail account used only when the primary account hits its daily sending limit
 * or rejects the login. Disabled unless app.mail.fallback.username/password are set.
 */
@Component
public class FallbackMailSender {

    private static final Logger logger = LoggerFactory.getLogger(FallbackMailSender.class);

    @FunctionalInterface
    public interface MessageComposer {
        void compose(MimeMessageHelper helper, String from) throws Exception;
    }

    private final JavaMailSenderImpl sender;

    public FallbackMailSender(
            @Value("${spring.mail.host:smtp.gmail.com}") String host,
            @Value("${spring.mail.port:587}") int port,
            @Value("${app.mail.fallback.username:}") String username,
            @Value("${app.mail.fallback.password:}") String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            this.sender = null;
            return;
        }
        JavaMailSenderImpl s = new JavaMailSenderImpl();
        s.setHost(host);
        s.setPort(port);
        s.setUsername(username.trim());
        s.setPassword(password);
        s.setDefaultEncoding("UTF-8");
        Properties props = s.getJavaMailProperties();
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.connectiontimeout", "5000");
        props.put("mail.smtp.timeout", "5000");
        props.put("mail.smtp.writetimeout", "5000");
        this.sender = s;
        logger.info("Fallback mail sender configured ({})", s.getUsername());
    }

    public boolean isConfigured() {
        return sender != null;
    }

    public void send(MessageComposer composer) throws Exception {
        MimeMessage message = sender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        composer.compose(helper, sender.getUsername());
        sender.send(message);
    }
}
