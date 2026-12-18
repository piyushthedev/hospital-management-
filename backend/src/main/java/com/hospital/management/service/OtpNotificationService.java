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

    private static final String KEY_STATUS = "status";
    private static final String KEY_DETAIL = "detail";
    private static final String STATUS_FAILED = "failed";

    @Value("${OTP_DEFAULT_COUNTRY_CODE:+91}")
    private String defaultCountryCode;

    @Value("${TWILIO_API_BASE_URL:https://api.twilio.com}")
    private String twilioApiBaseUrl;

    @Value("${FAST2SMS_API_URL:https://www.fast2sms.com/dev/bulkV2}")
    private String fast2SmsApiUrl;

    public Map<String, Object> dispatchOtp(String email, String phone, String code, String recipientName) {
        Map<String, Object> channels = new LinkedHashMap<>();
        boolean anyLiveSent = false;

        if (!HelperUtil.isBlank(email)) {
            Map<String, Object> emailStatus = sendEmailOtp(email, code, recipientName);
            channels.put("email", emailStatus);
            if ("sent".equals(emailStatus.get(KEY_STATUS))) {
                anyLiveSent = true;
            }
        }

        if (!HelperUtil.isBlank(phone)) {
            Map<String, Object> smsStatus = sendSmsOtp(phone, code);
            channels.put("sms", smsStatus);
            if ("sent".equals(smsStatus.get(KEY_STATUS))) {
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
            info.put(KEY_STATUS, "not_configured");
            info.put(KEY_DETAIL, "SMTP email not configured (set SMTP_HOST, SMTP_USER, SMTP_PASS on server)");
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
            info.put(KEY_STATUS, "sent");
            info.put(KEY_DETAIL, "OTP email sent to " + toEmail);
        } catch (Exception ex) {
            info.put(KEY_STATUS, STATUS_FAILED);
            info.put(KEY_DETAIL, "SMTP error: " + ex.getMessage());
        }
        return info;
    }

    private Map<String, Object> sendSmsOtp(String toPhone, String code) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("target", toPhone);

        if (!HelperUtil.isBlank(twilioSid) && !HelperUtil.isBlank(twilioToken) && !HelperUtil.isBlank(twilioFrom)) {
            String normalizedTo = formatE164(toPhone);
            String bodyText = "Metropolitan General Hospital OTP: " + code + " (valid for 5 minutes).";
            String form = "To=" + URLEncoder.encode(normalizedTo, StandardCharsets.UTF_8)
                    + "&From=" + URLEncoder.encode(twilioFrom, StandardCharsets.UTF_8)
                    + "&Body=" + URLEncoder.encode(bodyText, StandardCharsets.UTF_8);
            String basicAuth = Base64.getEncoder().encodeToString((twilioSid + ":" + twilioToken).getBytes(StandardCharsets.UTF_8));
            return sendFormPost(
                    info,
                    twilioApiBaseUrl + "/2010-04-01/Accounts/" + twilioSid + "/Messages.json",
                    "Authorization",
                    "Basic " + basicAuth,
                    form,
                    "Twilio SMS",
                    "OTP SMS sent via Twilio to " + normalizedTo
            );
        }

        if (!HelperUtil.isBlank(fast2SmsApiKey)) {
            String digits = toPhone.replaceAll("\\D", "");
            String local10 = digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
            String msg = "Metropolitan Hospital OTP: " + code + ". Valid for 5 minutes.";
            String form = "route=q&message=" + URLEncoder.encode(msg, StandardCharsets.UTF_8)
                    + "&language=english&flash=0&numbers=" + URLEncoder.encode(local10, StandardCharsets.UTF_8);
            return sendFormPost(
                    info,
                    fast2SmsApiUrl,
                    "authorization",
                    fast2SmsApiKey,
                    form,
                    "Fast2SMS",
                    "OTP SMS sent via Fast2SMS to " + local10
            );
        }

        info.put(KEY_STATUS, "not_configured");
        info.put(KEY_DETAIL, "SMS gateway not configured (set TWILIO_* or FAST2SMS_API_KEY on server)");
        return info;
    }

    private Map<String, Object> sendFormPost(
            Map<String, Object> info,
            String url,
            String authHeaderName,
            String authHeaderValue,
            String formBody,
            String providerName,
            String successDetail
    ) {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header(authHeaderName, authHeaderValue)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(formBody))
                    .build();

            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                info.put(KEY_STATUS, "sent");
                info.put(KEY_DETAIL, successDetail);
            } else {
                info.put(KEY_STATUS, STATUS_FAILED);
                info.put(KEY_DETAIL, providerName + " HTTP " + resp.statusCode());
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            info.put(KEY_STATUS, STATUS_FAILED);
            info.put(KEY_DETAIL, providerName + " interrupted: " + ex.getMessage());
        } catch (Exception ex) {
            info.put(KEY_STATUS, STATUS_FAILED);
            info.put(KEY_DETAIL, providerName + " error: " + ex.getMessage());
        }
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
