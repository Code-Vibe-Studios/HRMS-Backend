package com.hrms.common.email;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String fromAddress;

    @Value("${app.portal.login-url:http://localhost:3000/login}")
    private String loginUrl;

    @Async("mailTaskExecutor")
    public void sendUserCredentialsEmail(String to, String username, String password) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(to);
        message.setSubject("HRMS Portal - Login Credentials");
        message.setText("""
                Hi,

                Your account has been created.

                Username: %s
                Password: %s

                Please login and change your password immediately.

                %s

                Thanks,
                HRMS Team
                """.formatted(username, password, loginUrl));

        try {
            mailSender.send(message);
        } catch (Exception exception) {
            log.error("Failed to send credentials email to {}", to, exception);
        }
    }
}
