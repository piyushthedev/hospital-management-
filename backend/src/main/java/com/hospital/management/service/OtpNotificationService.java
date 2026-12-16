package com.hospital.management.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Dispatches OTP verification codes to Email (via SMTP if configured) and SMS (via Twilio/Webhook if configured),
 * falling back to simulated delivery metadata when external gateway credentials are not set.
 */
@Service
public class OtpNotificationService {

    @Value("${SMTP_HOST:}")
    private String smtpHost;

    @Value("${SMTP_PORT:587}")
    private int smtpPort;

    @Value("${SMTP_USER:}")
    private String smtpUser;

    @Value("${SMTP_PASS:}")
    private String smtpPass;

    @Value("${SMTP_FROM:}")
    private String smtpFrom;

    @Value("${TWILIO_ACCOUNT_SID:}")
    private String twilioSid;

    @Value("${TWILIO_AUTH_TOKEN:}")
    private String twilioToken;

    @Value("${TWILIO_FROM_NUMBER:}")
    private String twilioFrom;

    public Map<String, Object> dispatchOtp(String email, String phone, String code, String recipientName) {
        Map<String, Object> channels = new LinkedHashMap<>();
        boolean anyLiveSent = false;

        if (!HelperUtil.isBlank(email)) {
            Map<String, Object> emailStatus = sendEmailOtp(email, code, recipientName);
            channels.put("email", emailStatus);
            if ("sent".equals(emailStatus.get("status"))) {
                anyLiveSent = true;
            }
        }

        if (!HelperUtil.isBlank(phone)) {
            Map<String, Object> smsStatus = sendSmsOtp(phone, code, recipientName);
            channels.put("sms", smsStatus);
            if ("sent".equals(smsStatus.get("status"))) {
                anyLiveSent = true;
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("channels", channels);
        result.put("liveSent", anyLiveSent);
        result.put("simulated", !anyLiveSent);
        return result;
    }

    private Map<String, Object> sendEmailOtp(String toEmail, String code, String recipientName) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("target", toEmail);
        if (HelperUtil.isBlank(smtpHost) || HelperUtil.isBlank(smtpUser) || HelperUtil.isBlank(smtpPass)) {
            info.put("status", "simulated");
            info.put("detail", "SMTP not configured (set SMTP_HOST, SMTP_USER, SMTP_PASS for real email delivery)");
            return info;
        }

        try {
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(smtpHost);
            sender.setPort(smtpPort);
            sender.setUsername(smtpUser);
            sender.setPassword(smtpPass);

            Properties props = sender.getJavaMailProperties();
            props.put("mail.transport.protocol", "smtp");
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.timeout", "8000");
            props.put("mail.smtp.connectiontimeout", "8000");

            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(!HelperUtil.isBlank(smtpFrom) ? smtpFrom : smtpUser);
            msg.setTo(toEmail);
            msg.setSubject("Metropolitan General Hospital - Your 6-Digit Login OTP: " + code);
            msg.setText(String.format(
                    "Hello %s,%n%nYour Metropolitan General Hospital verification code is: %s%n%nThis code expires in 5 minutes. Never share this code with anyone.%n%nMetropolitan HealthTech Security",
                    !HelperUtil.isBlank(recipientName) ? recipientName : "User",
                    code
            ));

            sender.send(msg);
            info.put("status", "sent");
            info.put("detail", "Dispatched via SMTP to " + toEmail);
        } catch (Exception ex) {
            info.put("status", "simulated");
            info.put("detail", "SMTP fallback (" + ex.getMessage() + ")");
        }
        return info;
    }

    private Map<String, Object> sendSmsOtp(String toPhone, String code, String recipientName) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("target", toPhone);
        if (HelperUtil.isBlank(twilioSid) || HelperUtil.isBlank(twilioToken) || HelperUtil.isBlank(twilioFrom)) {
            info.put("status", "simulated");
            info.put("detail", "SMS gateway not configured (set TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, TWILIO_FROM_NUMBER for real SMS)");
            return info;
        }

        try {
            String normalizedTo = toPhone.startsWith("+") ? toPhone.replaceAll("[^+0-9]", "") : ("+" + toPhone.replaceAll("[^0-9]", ""));
            String bodyText = "Metropolitan General Hospital OTP: " + code + " (valid for 5 minutes).";
            String form = "To=" + URLEncoder.encode(normalizedTo, StandardCharsets.UTF_8)
                    + "&From=" + URLEncoder.encode(twilioFrom, StandardCharsets.UTF_8)
                    + "&Body=" + URLEncoder.encode(bodyText, StandardCharsets.UTF_8);

            String basicAuth = Base64.getEncoder().encodeToString((twilioSid + ":" + twilioToken).getBytes(StandardCharsets.UTF_8));
            HttpClient client = HttpClient.newHttpClient();
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.twilio.com/2010-04-01/Accounts/" + twilioSid + "/Messages.json"))
                    .header("Authorization", "Basic " + basicAuth)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();

            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                info.put("status", "sent");
                info.put("detail", "SMS sent to " + normalizedTo);
            } else {
                info.put("status", "simulated");
                info.put("detail", "SMS fallback (HTTP " + resp.statusCode() + ")");
            }
        } catch (Exception ex) {
            info.put("status", "simulated");
            info.put("detail", "SMS fallback (" + ex.getMessage() + ")");
        }
        return info;
    }
}
