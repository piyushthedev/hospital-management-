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
 * Dispatches OTP verification codes directly to Email (SMTP) and SMS (Twilio or Fast2SMS).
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

    @Value("${FAST2SMS_API_KEY:}")
    private String fast2SmsApiKey;

    @Value("${OTP_DEFAULT_COUNTRY_CODE:+91}")
    private String defaultCountryCode;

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
        return result;
    }

    private Map<String, Object> sendEmailOtp(String toEmail, String code, String recipientName) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("target", toEmail);
        if (HelperUtil.isBlank(smtpHost) || HelperUtil.isBlank(smtpUser) || HelperUtil.isBlank(smtpPass)) {
            info.put("status", "not_configured");
            info.put("detail", "SMTP email not configured (set SMTP_HOST, SMTP_USER, SMTP_PASS on server)");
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
            info.put("detail", "OTP email sent to " + toEmail);
        } catch (Exception ex) {
            info.put("status", "failed");
            info.put("detail", "SMTP error: " + ex.getMessage());
        }
        return info;
    }

    private Map<String, Object> sendSmsOtp(String toPhone, String code, String recipientName) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("target", toPhone);

        if (!HelperUtil.isBlank(twilioSid) && !HelperUtil.isBlank(twilioToken) && !HelperUtil.isBlank(twilioFrom)) {
            try {
                String normalizedTo = formatE164(toPhone);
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
                    info.put("detail", "OTP SMS sent via Twilio to " + normalizedTo);
                } else {
                    info.put("status", "failed");
                    info.put("detail", "Twilio SMS HTTP " + resp.statusCode());
                }
            } catch (Exception ex) {
                info.put("status", "failed");
                info.put("detail", "Twilio SMS error: " + ex.getMessage());
            }
            return info;
        }

        if (!HelperUtil.isBlank(fast2SmsApiKey)) {
            try {
                String digits = toPhone.replaceAll("\\D", "");
                String local10 = digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
                String msg = "Metropolitan Hospital OTP: " + code + ". Valid for 5 minutes.";
                String form = "route=q&message=" + URLEncoder.encode(msg, StandardCharsets.UTF_8)
                        + "&language=english&flash=0&numbers=" + URLEncoder.encode(local10, StandardCharsets.UTF_8);

                HttpClient client = HttpClient.newHttpClient();
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("https://www.fast2sms.com/dev/bulkV2"))
                        .header("authorization", fast2SmsApiKey)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form))
                        .build();

                HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                    info.put("status", "sent");
                    info.put("detail", "OTP SMS sent via Fast2SMS to " + local10);
                } else {
                    info.put("status", "failed");
                    info.put("detail", "Fast2SMS HTTP " + resp.statusCode());
                }
            } catch (Exception ex) {
                info.put("status", "failed");
                info.put("detail", "Fast2SMS error: " + ex.getMessage());
            }
            return info;
        }

        info.put("status", "not_configured");
        info.put("detail", "SMS gateway not configured (set TWILIO_* or FAST2SMS_API_KEY on server)");
        return info;
    }

    private String formatE164(String phone) {
        String trimmed = phone.trim();
        if (trimmed.startsWith("+")) {
            return "+" + trimmed.replaceAll("\\D", "");
        }
        String digits = trimmed.replaceAll("\\D", "");
        if (digits.length() == 10 && !HelperUtil.isBlank(defaultCountryCode)) {
            String cc = defaultCountryCode.startsWith("+") ? defaultCountryCode : ("+" + defaultCountryCode);
            return cc + digits;
        }
        return "+" + digits;
    }
}
