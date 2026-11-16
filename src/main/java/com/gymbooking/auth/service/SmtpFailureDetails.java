package com.gymbooking.auth.service;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.AddressException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.eclipse.angus.mail.smtp.SMTPSenderFailedException;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailSendException;

import javax.net.ssl.SSLException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class SmtpFailureDetails {
    private static final Pattern REPLY = Pattern.compile(
            "(?im)(?:^|\\bresponse:\\s*)([45]\\d{2})(?:[ -]+([45]\\.\\d{1,3}\\.\\d{1,3})(?=\\s|$))?(?=\\s|$)");

    static String describe(Throwable failure) {
        List<Throwable> causes = causes(failure);
        for (Throwable cause : causes) {
            String details = switch (cause) {
                case SMTPSenderFailedException rejected -> reply("MAIL FROM", rejected.getReturnCode(), rejected);
                case SMTPAddressFailedException rejected -> reply("RCPT TO", rejected.getReturnCode(), rejected);
                case SMTPSendFailedException rejected -> reply(stage(rejected.getCommand()), rejected.getReturnCode(), rejected);
                case AuthenticationFailedException rejected -> reply("AUTH", 0, rejected);
                case UnknownHostException ignored -> "phase=CONNECT reason=SMTP host could not be resolved. Check SMTP_HOST and DNS.";
                case ConnectException ignored -> "phase=CONNECT reason=SMTP connection failed. Check SMTP_HOST, SMTP_PORT and firewall rules.";
                case NoRouteToHostException ignored -> "phase=CONNECT reason=SMTP host was unreachable. Check network routing and firewall rules.";
                case SocketTimeoutException ignored -> "phase=TRANSPORT reason=SMTP connection or response timed out. Check server availability and firewall rules.";
                case SSLException ignored -> "phase=TLS reason=TLS negotiation failed. Check the SMTP port, TLS mode and server certificate.";
                case SocketException ignored -> "phase=TRANSPORT reason=The SMTP connection was interrupted. Check the network and SMTP server.";
                case AddressException ignored -> "phase=PREPARE reason=The configured sender or recipient address was invalid.";
                default -> null;
            };
            if (details != null) {
                return details;
            }
        }
        if (failure instanceof MailAuthenticationException) {
            return reply("AUTH", 0, failure);
        }
        if (failure instanceof MailParseException) {
            return "phase=PREPARE reason=The mail library could not build the message. Check its headers and encoding.";
        }
        for (Throwable cause : causes) {
            if (cause instanceof MessagingException && REPLY.matcher(Objects.toString(cause.getMessage(), "")).find()) {
                return reply("SMTP", 0, cause);
            }
        }
        Throwable lastCause = causes.getLast();
        StackTraceElement[] trace = lastCause.getStackTrace();
        return "phase=SMTP reason=Unexpected mail failure. exceptionChain=" + causes.stream()
                .map(cause -> cause.getClass().getSimpleName())
                .distinct()
                .collect(Collectors.joining(" -> ")) + " location=" + (trace.length == 0 ? "unknown" : trace[0]);
    }

    private static String reply(String phase, int code, Throwable failure) {
        String response = Objects.toString(failure.getMessage(), "");
        var match = REPLY.matcher(response);
        String status = null;
        if (match.find()) {
            code = code > 0 ? code : Integer.parseInt(match.group(1));
            status = match.group(2);
        }
        return "phase=" + phase + " smtpCode=" + (code > 0 ? code : "unknown")
                + " smtpStatus=" + (status == null ? "unknown" : status)
                + " reason=" + reason(phase, code, status, response.toLowerCase(Locale.ROOT));
    }

    private static String reason(String phase, int code, String status, String response) {
        if (response.contains("application password") || response.contains("parol prilozheniya")) {
            return "The provider required an app password. Set EMAIL_PASSWORD to a valid app password.";
        }
        if (response.contains("sending for this account is disabled")) {
            return "The provider disabled sending for the configured account. Check its security settings.";
        }
        if (response.contains("rate limit") || response.contains("ratelimit")) {
            return "The provider rate-limited the SMTP account. Check its sending limits.";
        }
        if ("AUTH".equals(phase) || code == 535) {
            return "SMTP authentication failed. Check SMTP_AUTH, SMTP_USERNAME and EMAIL_PASSWORD.";
        }
        if (code == 530 && response.contains("starttls")) {
            return "The provider required STARTTLS before sending. Check SMTP_STARTTLS and SMTP_PORT.";
        }
        if (response.contains("spam message")) {
            return "The provider rejected the message as spam. Check its sending policy.";
        }
        if (response.contains("user not found") || response.contains("no such user") || "5.1.1".equals(status)) {
            return "The recipient mailbox was not found. Check the recipient address.";
        }
        if (response.contains("mailbox full") || (status != null && status.endsWith(".2.2"))) {
            return "The recipient mailbox was full.";
        }
        if ("MAIL FROM".equals(phase)) {
            return "The provider rejected the sender. Check that SENDING_EMAIL is authorized for this SMTP account.";
        }
        if ("RCPT TO".equals(phase)) {
            return "The provider rejected the recipient. Check the address and the provider's relay policy.";
        }
        if (code >= 400 && code < 500) {
            return "The provider temporarily rejected the request. Check server availability and sending limits.";
        }
        return "The provider rejected the SMTP request. Check its policy using the reported status.";
    }

    private static String stage(String command) {
        if (command == null) {
            return "SMTP";
        }
        if (command.startsWith("MAIL FROM")) {
            return "MAIL FROM";
        }
        if (command.startsWith("RCPT TO")) {
            return "RCPT TO";
        }
        return command.equals(".") || command.equals("DATA") ? "DATA" : "SMTP";
    }

    private static List<Throwable> causes(Throwable failure) {
        var seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        var pending = new ArrayDeque<Throwable>();
        var result = new ArrayList<Throwable>();
        pending.add(failure);
        while (!pending.isEmpty()) {
            Throwable cause = pending.removeFirst();
            if (!seen.add(cause)) {
                continue;
            }
            result.add(cause);
            if (cause instanceof MailSendException sendFailure) {
                Collections.addAll(pending, sendFailure.getMessageExceptions());
            }
            if (cause.getCause() != null) {
                pending.add(cause.getCause());
            }
        }
        return result;
    }
}
