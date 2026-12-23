
package com.example.project.service;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${rader.admin.email}")
    private String adminEmail;

    // Captain/Admin frontend URL
    @Value("${rader.frontend.url:http://localhost:5174}")
    private String frontendUrl;

    @Value("${rader.mail.from:}")
    private String fromEmail;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void sendCaptainRegistrationNotification(
            String captainName, String captainEmail) {

        sendCaptainRegistrationNotification(
                captainName, captainEmail, null);
    }

    public void sendCaptainRegistrationNotification(
            String captainName,
            String captainEmail,
            Long captainId) {

        try {
            SimpleMailMessage message = new SimpleMailMessage();

            message.setTo(adminEmail);

            if (fromEmail != null && !fromEmail.isBlank()) {
                message.setFrom(fromEmail);
            }

            String uniqueId = UUID.randomUUID()
                    .toString()
                    .substring(0, 8);

            message.setSubject(
                    "RADER - New Captain Registration - " + uniqueId
            );

            String baseUrl = frontendUrl.replaceAll("/+$", "");

            String dashboardLink = baseUrl + "/admin/dashboard";

            if (captainId != null) {
                dashboardLink += "?captainId=" + captainId;
            }

            message.setText(
                    "New Captain Registration Received!\n\n"
                    + "Captain Name: " + captainName + "\n"
                    + "Captain Email: " + captainEmail + "\n"
                    + "Captain ID: " + captainId + "\n\n"
                    + "Open the RADER Admin Dashboard to review "
                    + "the uploaded documents:\n"
                    + dashboardLink + "\n\n"
                    + "Login as Admin is required before reviewing "
                    + "or approving."
            );

            mailSender.send(message);

            System.out.println(
                    "SUCCESS: Captain registration email sent to "
                    + adminEmail
            );

            System.out.println(
                    "Admin Dashboard Link: " + dashboardLink
            );

        } catch (Exception e) {
            System.err.println(
                    "FAILED: Captain registration email"
            );
            e.printStackTrace();
        }
    }

    public void sendPasswordResetOtp(String email, String otp) {

        SimpleMailMessage message = new SimpleMailMessage();

        message.setTo(email);

        if (fromEmail != null && !fromEmail.isBlank()) {
            message.setFrom(fromEmail);
        }

        message.setSubject("RADER - Password Reset OTP");

        message.setText(
                "Hello Captain,\n\n"
                + "Your RADER password reset OTP is: " + otp + "\n\n"
                + "This OTP is valid for 5 minutes.\n"
                + "Do not share this OTP with anyone.\n\n"
                + "If you did not request this password reset, "
                + "please ignore this email.\n\n"
                + "Regards,\nRADER Team"
        );

        mailSender.send(message);
    }
}
