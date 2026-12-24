package com.ngo.impact.service;

import com.ngo.impact.entity.*;
import com.ngo.impact.exception.ResourceNotFoundException;
import com.ngo.impact.repository.ContactMessageRepository;
import com.ngo.impact.repository.EmailNotificationRepository;
import com.ngo.impact.repository.UserRepository;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Persistent transactional email outbox with deduplication, role-based recipient resolution,
 * and scheduled automatic retries.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EmailNotificationService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final EmailNotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final ContactMessageRepository contactMessageRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectProvider<EmailNotificationService> selfProvider;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${app.mail.from:no-reply@aasha-impact.org}")
    private String mailFrom;

    @Value("${app.mail.admin-portal-url:http://localhost:5174}")
    private String adminPortalUrl;

    @Value("${app.mail.default-admin-email:}")
    private String defaultAdminEmail;

    @Value("${app.ngo.name:Aasha Foundation for Social Impact}")
    private String ngoName;

    @Value("${app.ngo.email:contact@aasha-impact.org}")
    private String ngoEmail;

    @Value("${app.ngo.phone:+91 98765 43210}")
    private String ngoPhone;

    @Value("${app.ngo.address:Aasha Foundation Center, Sector 4, New Delhi - 110001}")
    private String ngoAddress;

    /** Direct SMTP send for short-lived OTP verification emails (does not store plaintext OTP in outbox). */
    public boolean sendOtpEmail(String recipientEmail, String purposeLabel, String otpCode, int expiryMinutes) {
        if (!isSmtpReady()) {
            log.warn("SMTP is not configured; cannot send OTP email to {} for {}", recipientEmail, purposeLabel);
            return false;
        }
        try {
            JavaMailSender sender = mailSenderProvider.getIfAvailable();
            if (sender == null) return false;
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(recipientEmail);
            helper.setSubject(ngoName + " — Your " + purposeLabel + " OTP Code");
            String text = "Your one-time verification code for " + purposeLabel + " is: " + otpCode + "\n\n"
                    + "This code expires in " + expiryMinutes + " minutes and can only be used once.\n"
                    + "If you did not request this code, please ignore this email.\n\n" + ngoName;
            String html = "<div style=\"font-family:sans-serif;max-width:480px;line-height:1.6\">"
                    + "<h2>" + esc(purposeLabel) + " Verification</h2>"
                    + "<p>Use the one-time code below:</p>"
                    + "<div style=\"font-size:28px;font-weight:bold;letter-spacing:6px;padding:12px 16px;background:#f4f4f5;border-radius:8px;display:inline-block\">"
                    + esc(otpCode) + "</div>"
                    + "<p style=\"margin-top:16px\">This code expires in <strong>" + expiryMinutes + " minutes</strong> and can only be used once.</p>"
                    + "<p style=\"color:#666;font-size:12px\">If you did not request this code, please ignore this email.</p></div>";
            helper.setText(text, html);
            sender.send(message);
            return true;
        } catch (Exception e) {
            log.error("Failed to send OTP email to {}: {}", recipientEmail, e.getMessage());
            return false;
        }
    }

    public boolean isSmtpReady() {
        return mailEnabled && StringUtils.hasText(mailHost) && mailSenderProvider.getIfAvailable() != null;
    }

    @Transactional
    public void enqueuePurchaseNotifications(Order order, Payment payment, String excelSyncStatus) {
        if (order == null || order.getId() == null) return;
        List<Long> queuedIds = new ArrayList<>();

        String customerName = (order.getUser().getFirstName() + " " + order.getUser().getLastName()).trim();
        String customerEmail = order.getUser().getEmail();
        String txRef = payment != null && StringUtils.hasText(payment.getRazorpayPaymentId())
                ? payment.getRazorpayPaymentId()
                : (payment != null && StringUtils.hasText(payment.getRazorpayOrderId()) ? payment.getRazorpayOrderId() : "N/A");
        String payMethod = payment != null && StringUtils.hasText(payment.getPaymentMethod())
                ? payment.getPaymentMethod()
                : (payment != null ? payment.getPaymentGateway() : "RAZORPAY");
        String orderDate = (order.getCreatedAt() != null ? order.getCreatedAt() : LocalDateTime.now()).format(DT_FMT);
        String giftFeeStr = order.getGiftFee() != null ? order.getGiftFee().toPlainString() : "0.00";
        String coinDiscountStr = order.getCoinDiscountAmount() != null ? order.getCoinDiscountAmount().toPlainString() : "0.00";
        String deliveryEst = order.getEstimatedDeliveryDate() != null
                ? order.getEstimatedDeliveryDate() + " (" + (order.getEstimatedDeliveryDays() != null ? order.getEstimatedDeliveryDays() + " days" : "")
                    + (StringUtils.hasText(order.getDeliveryZone()) ? ", " + order.getDeliveryZone() : "") + ")"
                : "Standard shipping";
        String giftLineText = Boolean.TRUE.equals(order.getIsGift())
                ? "Gift Order: Yes (Fee: INR " + giftFeeStr + ")"
                    + (StringUtils.hasText(order.getGiftMessage()) ? "\nGift Message: " + order.getGiftMessage() : "") + "\n"
                : "";
        String giftLineHtml = Boolean.TRUE.equals(order.getIsGift())
                ? "<strong>Gift Order:</strong> Yes (Fee: INR " + esc(giftFeeStr) + ")<br>"
                    + (StringUtils.hasText(order.getGiftMessage()) ? "<strong>Gift Message:</strong> " + esc(order.getGiftMessage()) + "<br>" : "")
                : "";
        String chargesText = "Subtotal: INR " + order.getSubtotal().toPlainString() + "\n"
                + "Shipping: INR " + order.getShippingAmount().toPlainString() + "\n"
                + "Tax: INR " + order.getTaxAmount().toPlainString() + "\n"
                + (Boolean.TRUE.equals(order.getIsGift()) ? "Gift Fee: INR " + giftFeeStr + "\n" : "")
                + (order.getSafeCoinsRedeemed() > 0 ? "Loyalty Coins Redeemed (" + order.getSafeCoinsRedeemed() + "): -INR " + coinDiscountStr + "\n" : "")
                + "Total Amount: INR " + order.getTotalAmount().toPlainString() + "\n"
                + "Loyalty Coins to Earn on Delivery: " + order.getSafeCoinsEarned() + "\n";
        String chargesHtml = "<strong>Subtotal:</strong> INR " + esc(order.getSubtotal().toPlainString()) + "<br>"
                + "<strong>Shipping:</strong> INR " + esc(order.getShippingAmount().toPlainString()) + "<br>"
                + "<strong>Tax:</strong> INR " + esc(order.getTaxAmount().toPlainString()) + "<br>"
                + (Boolean.TRUE.equals(order.getIsGift()) ? "<strong>Gift Fee:</strong> INR " + esc(giftFeeStr) + "<br>" : "")
                + (order.getSafeCoinsRedeemed() > 0 ? "<strong>Loyalty Coins Redeemed (" + order.getSafeCoinsRedeemed() + "):</strong> -INR " + esc(coinDiscountStr) + "<br>" : "")
                + "<strong>Total Amount:</strong> INR " + esc(order.getTotalAmount().toPlainString()) + "<br>"
                + "<strong>Loyalty Coins (credited on delivery):</strong> " + order.getSafeCoinsEarned() + "<br>";

        StringBuilder itemsText = new StringBuilder();
        StringBuilder itemsHtml = new StringBuilder("<ul>");
        for (OrderItem item : order.getItems()) {
            itemsText.append(" - ").append(item.getProductName())
                    .append(" x ").append(item.getQuantity())
                    .append(" @ INR ").append(item.getUnitPrice().toPlainString())
                    .append(" = INR ").append(item.getTotalPrice().toPlainString()).append('\n');
            itemsHtml.append("<li><strong>").append(esc(item.getProductName())).append("</strong> &times; ")
                    .append(item.getQuantity()).append(" @ INR ").append(item.getUnitPrice().toPlainString())
                    .append(" = <strong>INR ").append(item.getTotalPrice().toPlainString()).append("</strong></li>");
        }
        itemsHtml.append("</ul>");

        // 1. Customer confirmation
        String custSubject = ngoName + " — Order Confirmation (" + order.getOrderNumber() + ")";
        String custText = "Dear " + customerName + ",\n\n"
                + "Thank you for your purchase with " + ngoName + "!\n\n"
                + "Order ID: " + order.getOrderNumber() + "\n"
                + "Order Date: " + orderDate + "\n"
                + "Payment Status: " + order.getPaymentStatus().name() + "\n"
                + "Payment Method: " + payMethod + "\n"
                + "Transaction Reference: " + txRef + "\n"
                + chargesText
                + giftLineText
                + "Estimated Delivery: " + deliveryEst + "\n\n"
                + "Items:\n" + itemsText + "\n"
                + "Delivery Address:\n" + order.getShippingAddressSnapshot() + "\n\n"
                + "Thank you for supporting artisans and communities with " + ngoName + "!\n\n"
                + ngoName + "\n" + ngoEmail + " | " + ngoPhone + "\n" + ngoAddress;
        String custHtml = "<div style=\"font-family:sans-serif;max-width:600px;line-height:1.5\">"
                + "<h2>Thank you for your purchase, " + esc(customerName) + "!</h2>"
                + "<p>Your order with <strong>" + esc(ngoName) + "</strong> has been confirmed. Thank you for supporting artisans and community impact!</p>"
                + "<p><strong>Order ID:</strong> " + esc(order.getOrderNumber()) + "<br>"
                + "<strong>Order Date:</strong> " + esc(orderDate) + "<br>"
                + "<strong>Payment Status:</strong> " + esc(order.getPaymentStatus().name()) + " (" + esc(payMethod) + ")<br>"
                + "<strong>Transaction Reference:</strong> " + esc(txRef) + "<br>"
                + chargesHtml
                + giftLineHtml
                + "<strong>Estimated Delivery:</strong> " + esc(deliveryEst) + "</p>"
                + "<h3>Purchased Products</h3>" + itemsHtml
                + "<p><strong>Delivery Information:</strong><br>" + esc(order.getShippingAddressSnapshot()) + "</p>"
                + "<hr><p style=\"font-size:12px;color:#666\">" + esc(ngoName) + "<br>"
                + esc(ngoEmail) + " | " + esc(ngoPhone) + "<br>" + esc(ngoAddress) + "</p></div>";

        enqueueOne("PURCHASE_CUSTOMER:" + order.getId(), EmailNotification.EventType.PURCHASE_CUSTOMER,
                customerEmail, "CUSTOMER", custSubject, custText, custHtml,
                "ORDER", String.valueOf(order.getId()), queuedIds);

        // 2. Admin & Super Admin notifications (role-based, no hardcoded emails)
        String orderLink = trimTrailingSlash(adminPortalUrl) + "/orders?query=" + order.getOrderNumber();
        String adminSubject = "New Purchase Recorded: " + order.getOrderNumber() + " (INR " + order.getTotalAmount().toPlainString() + ")";
        String adminText = "New purchase confirmed on " + ngoName + "\n\n"
                + "Order ID: " + order.getOrderNumber() + "\n"
                + "Customer: " + customerName + " (" + customerEmail + ", " + safe(order.getUser().getPhone()) + ")\n"
                + "Order Date: " + orderDate + "\n"
                + "Order Status: " + order.getOrderStatus().name() + "\n"
                + "Payment Status: " + order.getPaymentStatus().name() + " | Method: " + payMethod + "\n"
                + "Transaction ID: " + txRef + "\n"
                + chargesText
                + giftLineText
                + "Estimated Delivery: " + deliveryEst + "\n"
                + "Delivery Address: " + order.getShippingAddressSnapshot() + "\n"
                + "Excel Sync Status: " + safe(excelSyncStatus) + "\n\n"
                + "Items:\n" + itemsText + "\n"
                + "View Order in Admin Portal: " + orderLink;
        String adminHtml = "<div style=\"font-family:sans-serif;max-width:600px;line-height:1.5\">"
                + "<h2>New Purchase Notification — " + esc(order.getOrderNumber()) + "</h2>"
                + "<p><strong>Customer:</strong> " + esc(customerName) + " (" + esc(customerEmail)
                + (StringUtils.hasText(order.getUser().getPhone()) ? ", " + esc(order.getUser().getPhone()) : "") + ")<br>"
                + "<strong>Order Status:</strong> " + esc(order.getOrderStatus().name()) + "<br>"
                + "<strong>Payment Status:</strong> " + esc(order.getPaymentStatus().name()) + " (" + esc(payMethod) + ")<br>"
                + "<strong>Transaction ID:</strong> " + esc(txRef) + "<br>"
                + chargesHtml
                + giftLineHtml
                + "<strong>Estimated Delivery:</strong> " + esc(deliveryEst) + "<br>"
                + "<strong>Delivery Address:</strong> " + esc(order.getShippingAddressSnapshot()) + "<br>"
                + "<strong>Excel Sync Status:</strong> " + esc(safe(excelSyncStatus)) + "</p>"
                + "<h3>Products</h3>" + itemsHtml
                + "<p><a href=\"" + esc(orderLink) + "\">Open Order in Admin Portal</a></p></div>";

        for (User sa : userRepository.findByRoleAndActiveTrue(User.Role.SUPER_ADMIN)) {
            enqueueOne("PURCHASE_SUPER_ADMIN:" + order.getId() + ":" + sa.getEmail().toLowerCase(Locale.ROOT),
                    EmailNotification.EventType.PURCHASE_SUPER_ADMIN,
                    sa.getEmail(), User.Role.SUPER_ADMIN.name(), adminSubject, adminText, adminHtml,
                    "ORDER", String.valueOf(order.getId()), queuedIds);
        }

        for (String adminEmail : resolveAdminRecipients(null)) {
            enqueueOne("PURCHASE_ADMIN:" + order.getId() + ":" + adminEmail.toLowerCase(Locale.ROOT),
                    EmailNotification.EventType.PURCHASE_ADMIN,
                    adminEmail, User.Role.ADMIN.name(), adminSubject, adminText, adminHtml,
                    "ORDER", String.valueOf(order.getId()), queuedIds);
        }

        scheduleDispatchAfterCommit(queuedIds);
    }

    @Transactional
    public void enqueueExportNotification(ReportExportLog exportLog) {
        if (exportLog == null || exportLog.getId() == null) return;
        List<Long> queuedIds = new ArrayList<>();
        String logsLink = trimTrailingSlash(adminPortalUrl) + "/export-logs";
        String subject = "Report Exported: " + exportLog.getReportType() + " (" + exportLog.getExportFormat() + ")";
        String text = "An administrator generated a report export.\n\n"
                + "Export ID: " + exportLog.getExportCode() + "\n"
                + "Administrator: " + exportLog.getAdminName() + " (" + exportLog.getAdminEmail() + ")\n"
                + "Report Type: " + exportLog.getReportType() + "\n"
                + "Format: " + exportLog.getExportFormat() + "\n"
                + "Date Range: " + safe(exportLog.getDateRangeLabel()) + "\n"
                + "Filters: " + safe(exportLog.getFilterSummary()) + "\n"
                + "Records Exported: " + exportLog.getRecordCount() + "\n"
                + "Export Status: " + exportLog.getStatus() + "\n"
                + "Export Date & Time: " + (exportLog.getCreatedAt() != null ? exportLog.getCreatedAt().format(DT_FMT) : LocalDateTime.now().format(DT_FMT)) + "\n\n"
                + "Review Export Activity Logs: " + logsLink;
        String html = "<div style=\"font-family:sans-serif;max-width:600px;line-height:1.5\">"
                + "<h2>Report Export Activity Notification</h2>"
                + "<p><strong>Export ID:</strong> " + esc(exportLog.getExportCode()) + "<br>"
                + "<strong>Administrator:</strong> " + esc(exportLog.getAdminName()) + " (" + esc(exportLog.getAdminEmail()) + ")<br>"
                + "<strong>Report Type:</strong> " + esc(exportLog.getReportType()) + "<br>"
                + "<strong>Format:</strong> " + esc(exportLog.getExportFormat()) + "<br>"
                + "<strong>Date Range:</strong> " + esc(safe(exportLog.getDateRangeLabel())) + "<br>"
                + "<strong>Filters:</strong> " + esc(safe(exportLog.getFilterSummary())) + "<br>"
                + "<strong>Records Exported:</strong> " + exportLog.getRecordCount() + "<br>"
                + "<strong>Status:</strong> " + esc(exportLog.getStatus()) + "</p>"
                + "<p><a href=\"" + esc(logsLink) + "\">View Export Activity Logs</a></p></div>";

        for (User sa : userRepository.findByRoleAndActiveTrue(User.Role.SUPER_ADMIN)) {
            enqueueOne("EXPORT_SUPER_ADMIN:" + exportLog.getId() + ":" + sa.getEmail().toLowerCase(Locale.ROOT),
                    EmailNotification.EventType.EXPORT_SUPER_ADMIN,
                    sa.getEmail(), User.Role.SUPER_ADMIN.name(), subject, text, html,
                    "REPORT_EXPORT", exportLog.getExportCode(), queuedIds);
        }
        scheduleDispatchAfterCommit(queuedIds);
    }

    @Transactional
    public void enqueueContactNotifications(ContactMessage contact) {
        enqueueContactNotifications(contact, false);
    }

    @Transactional
    public void resendContactNotifications(Long contactId) {
        ContactMessage contact = contactMessageRepository.findById(contactId)
                .orElseThrow(() -> new ResourceNotFoundException("Contact message not found"));
        contact.setEmailNotificationStatus(ContactMessage.EmailNotificationStatus.PENDING);
        contact.setNotificationError(null);
        contactMessageRepository.save(contact);

        List<EmailNotification> existing = notificationRepository
                .findByRelatedEntityTypeAndRelatedEntityId("CONTACT_MESSAGE", String.valueOf(contactId));
        if (existing.isEmpty()) {
            enqueueContactNotifications(contact, true);
            return;
        }
        List<Long> retryIds = new ArrayList<>();
        for (EmailNotification n : existing) {
            if (n.getStatus() != EmailNotification.Status.SENT) {
                n.setStatus(EmailNotification.Status.PENDING);
                n.setAttempts(0);
                n.setNextRetryAt(LocalDateTime.now());
                n.setLastError(null);
                notificationRepository.save(n);
                retryIds.add(n.getId());
            }
        }
        if (retryIds.isEmpty()) {
            // Re-enqueue a fresh manual resend batch keyed by timestamp
            enqueueContactNotifications(contact, true);
        } else {
            scheduleDispatchAfterCommit(retryIds);
        }
    }

    private void enqueueContactNotifications(ContactMessage contact, boolean manualResend) {
        if (contact == null || contact.getId() == null) return;
        List<Long> queuedIds = new ArrayList<>();
        String link = trimTrailingSlash(adminPortalUrl) + "/messages?query=" + contact.getId();
        String submittedAt = (contact.getCreatedAt() != null ? contact.getCreatedAt() : LocalDateTime.now()).format(DT_FMT);
        String suffix = manualResend ? ":RESEND:" + System.currentTimeMillis() : "";

        String subject = "[Contact #" + contact.getId() + "] " + contact.getSubject();
        String text = "Customer Contact Submission Received\n\n"
                + "Submission ID: #" + contact.getId() + "\n"
                + "Customer Name: " + contact.getName() + "\n"
                + "Customer Email: " + contact.getEmail() + "\n"
                + "Customer Phone: " + safe(contact.getPhone()) + "\n"
                + "Subject: " + contact.getSubject() + "\n"
                + "Submission Date & Time: " + submittedAt + "\n"
                + "Current Issue Status: " + contact.getStatus().name() + "\n"
                + (StringUtils.hasText(contact.getAssignedToEmail())
                    ? "Assigned To: " + safe(contact.getAssignedToName()) + " (" + contact.getAssignedToEmail() + ")\n"
                    : "")
                + "\nMessage:\n" + contact.getMessage() + "\n\n"
                + "Open in Admin Portal: " + link;
        String html = "<div style=\"font-family:sans-serif;max-width:600px;line-height:1.5\">"
                + "<h2>Customer Contact Submission #" + contact.getId() + "</h2>"
                + "<p><strong>Customer:</strong> " + esc(contact.getName()) + " (" + esc(contact.getEmail())
                + (StringUtils.hasText(contact.getPhone()) ? ", " + esc(contact.getPhone()) : "") + ")<br>"
                + "<strong>Subject:</strong> " + esc(contact.getSubject()) + "<br>"
                + "<strong>Submitted:</strong> " + esc(submittedAt) + "<br>"
                + "<strong>Status:</strong> " + esc(contact.getStatus().name()) + "</p>"
                + "<blockquote style=\"background:#f8fafc;padding:12px;border-left:3px solid #d97706\">"
                + esc(contact.getMessage()).replace("\n", "<br>") + "</blockquote>"
                + "<p><a href=\"" + esc(link) + "\">View Contact Submission in Admin Portal</a></p></div>";

        for (User sa : userRepository.findByRoleAndActiveTrue(User.Role.SUPER_ADMIN)) {
            enqueueOne("CONTACT_SUPER_ADMIN:" + contact.getId() + ":" + sa.getEmail().toLowerCase(Locale.ROOT) + suffix,
                    EmailNotification.EventType.CONTACT_SUPER_ADMIN,
                    sa.getEmail(), User.Role.SUPER_ADMIN.name(), subject, text, html,
                    "CONTACT_MESSAGE", String.valueOf(contact.getId()), queuedIds);
        }

        for (String adminEmail : resolveAdminRecipients(contact.getAssignedToEmail())) {
            enqueueOne("CONTACT_ADMIN:" + contact.getId() + ":" + adminEmail.toLowerCase(Locale.ROOT) + suffix,
                    EmailNotification.EventType.CONTACT_ADMIN,
                    adminEmail, User.Role.ADMIN.name(), subject, text, html,
                    "CONTACT_MESSAGE", String.valueOf(contact.getId()), queuedIds);
        }

        scheduleDispatchAfterCommit(queuedIds);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void dispatchOne(Long notificationId) {
        EmailNotification n = notificationRepository.findById(notificationId).orElse(null);
        if (n == null || n.getStatus() == EmailNotification.Status.SENT) return;

        LocalDateTime now = LocalDateTime.now();
        n.setAttempts(n.getAttempts() + 1);

        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (!mailEnabled || !StringUtils.hasText(mailHost) || sender == null) {
            n.setStatus(EmailNotification.Status.FAILED);
            n.setLastError("SMTP mail delivery is not configured (set MAIL_ENABLED=true and MAIL_HOST/credentials).");
            n.setNextRetryAt(now.plusMinutes(backoffMinutes(n.getAttempts())));
            notificationRepository.save(n);
            syncContactNotificationStatus(n);
            return;
        }

        try {
            MimeMessage msg = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, true, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(n.getRecipientEmail());
            helper.setSubject(n.getSubject());
            if (StringUtils.hasText(n.getBodyHtml())) {
                helper.setText(n.getBodyText(), n.getBodyHtml());
            } else {
                helper.setText(n.getBodyText(), false);
            }
            sender.send(msg);

            n.setStatus(EmailNotification.Status.SENT);
            n.setSentAt(now);
            n.setNextRetryAt(null);
            n.setLastError(null);
            notificationRepository.save(n);
            syncContactNotificationStatus(n);
        } catch (Exception ex) {
            String err = truncateError(ex.getMessage());
            n.setStatus(EmailNotification.Status.FAILED);
            n.setLastError(err);
            n.setNextRetryAt(now.plusMinutes(backoffMinutes(n.getAttempts())));
            notificationRepository.save(n);
            syncContactNotificationStatus(n);
            log.warn("Email delivery failed for {} (attempt {}): {}", n.getRecipientEmail(), n.getAttempts(), err);
        }
    }

    @Scheduled(fixedDelay = 30000)
    public void retryDueNotifications() {
        if (!isSmtpReady()) return;
        List<EmailNotification> due = notificationRepository
                .findByStatusInAndNextRetryAtLessThanEqualOrderByCreatedAtAsc(
                        List.of(EmailNotification.Status.PENDING, EmailNotification.Status.FAILED),
                        LocalDateTime.now());
        for (EmailNotification n : due) {
            if (n.getAttempts() >= n.getMaxAttempts()) continue;
            selfProvider.getObject().dispatchOne(n.getId());
        }
    }

    public EmailNotification retryNotificationNow(Long id) {
        selfProvider.getObject().resetNotificationForRetry(id);
        selfProvider.getObject().dispatchOne(id);
        return notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Email notification not found"));
    }

    @Transactional
    public void resetNotificationForRetry(Long id) {
        EmailNotification n = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Email notification not found"));
        n.setStatus(EmailNotification.Status.PENDING);
        n.setAttempts(0);
        n.setNextRetryAt(LocalDateTime.now());
        notificationRepository.save(n);
    }

    public Page<EmailNotification> searchNotifications(String status, String eventType, String query, int page, int size) {
        EmailNotification.Status parsedStatus = StringUtils.hasText(status)
                ? EmailNotification.Status.valueOf(status.trim().toUpperCase(Locale.ROOT))
                : null;
        EmailNotification.EventType parsedEvent = StringUtils.hasText(eventType)
                ? EmailNotification.EventType.valueOf(eventType.trim().toUpperCase(Locale.ROOT))
                : null;
        return notificationRepository.searchAdmin(
                parsedStatus, parsedEvent, query,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)), Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    public Map<String, Long> getDeliverySummary() {
        Map<String, Long> summary = new LinkedHashMap<>();
        summary.put("sent", notificationRepository.countByStatus(EmailNotification.Status.SENT));
        summary.put("pending", notificationRepository.countByStatus(EmailNotification.Status.PENDING));
        summary.put("failed", notificationRepository.countByStatus(EmailNotification.Status.FAILED));
        summary.put("total", notificationRepository.count());
        return summary;
    }

    private void syncContactNotificationStatus(EmailNotification n) {
        if (!"CONTACT_MESSAGE".equals(n.getRelatedEntityType()) || !StringUtils.hasText(n.getRelatedEntityId())) {
            return;
        }
        try {
            Long contactId = Long.parseLong(n.getRelatedEntityId());
            ContactMessage contact = contactMessageRepository.findById(contactId).orElse(null);
            if (contact == null) return;
            List<EmailNotification> all = notificationRepository
                    .findByRelatedEntityTypeAndRelatedEntityId("CONTACT_MESSAGE", n.getRelatedEntityId());
            long sent = all.stream().filter(e -> e.getStatus() == EmailNotification.Status.SENT).count();
            long failed = all.stream().filter(e -> e.getStatus() == EmailNotification.Status.FAILED).count();
            long pending = all.stream().filter(e -> e.getStatus() == EmailNotification.Status.PENDING).count();

            if (sent == all.size() && sent > 0) {
                contact.setEmailNotificationStatus(ContactMessage.EmailNotificationStatus.SENT);
                contact.setLastNotifiedAt(LocalDateTime.now());
                contact.setNotificationError(null);
            } else if (sent > 0 && (failed > 0 || pending > 0)) {
                contact.setEmailNotificationStatus(ContactMessage.EmailNotificationStatus.PARTIAL);
                contact.setLastNotifiedAt(LocalDateTime.now());
                contact.setNotificationError(all.stream()
                        .map(EmailNotification::getLastError)
                        .filter(StringUtils::hasText)
                        .findFirst().orElse(null));
            } else if (failed > 0 && pending == 0) {
                contact.setEmailNotificationStatus(ContactMessage.EmailNotificationStatus.FAILED);
                contact.setNotificationError(all.stream()
                        .map(EmailNotification::getLastError)
                        .filter(StringUtils::hasText)
                        .findFirst().orElse(null));
            } else {
                contact.setEmailNotificationStatus(ContactMessage.EmailNotificationStatus.PENDING);
            }
            contactMessageRepository.save(contact);
        } catch (NumberFormatException ignored) {
        }
    }

    private List<String> resolveAdminRecipients(String assignedAdminEmail) {
        Set<String> emails = new LinkedHashSet<>();
        if (StringUtils.hasText(assignedAdminEmail)) {
            emails.add(assignedAdminEmail.trim());
        } else {
            for (User admin : userRepository.findByRoleAndActiveTrue(User.Role.ADMIN)) {
                if (StringUtils.hasText(admin.getEmail())) {
                    emails.add(admin.getEmail().trim());
                }
            }
        }
        if (emails.isEmpty() && StringUtils.hasText(defaultAdminEmail)) {
            emails.add(defaultAdminEmail.trim());
        }
        return new ArrayList<>(emails);
    }

    private void enqueueOne(String dedupKey,
                            EmailNotification.EventType eventType,
                            String recipientEmail,
                            String recipientRole,
                            String subject,
                            String bodyText,
                            String bodyHtml,
                            String entityType,
                            String entityId,
                            List<Long> queuedIds) {
        if (!StringUtils.hasText(recipientEmail)) return;
        if (notificationRepository.findByDedupKey(dedupKey).isPresent()) return;
        try {
            EmailNotification saved = notificationRepository.save(EmailNotification.builder()
                    .dedupKey(dedupKey)
                    .eventType(eventType)
                    .recipientEmail(recipientEmail.trim())
                    .recipientRole(recipientRole)
                    .subject(subject)
                    .bodyText(bodyText)
                    .bodyHtml(bodyHtml)
                    .relatedEntityType(entityType)
                    .relatedEntityId(entityId)
                    .status(EmailNotification.Status.PENDING)
                    .nextRetryAt(LocalDateTime.now())
                    .build());
            queuedIds.add(saved.getId());
        } catch (DataIntegrityViolationException duplicate) {
            log.debug("Skipped duplicate email notification {}", dedupKey);
        }
    }

    private void scheduleDispatchAfterCommit(List<Long> queuedIds) {
        if (queuedIds.isEmpty()) return;
        eventPublisher.publishEvent(new AutomationEventListener.EmailDispatchRequestedEvent(List.copyOf(queuedIds)));
    }

    private static long backoffMinutes(int attempt) {
        return switch (Math.max(1, attempt)) {
            case 1 -> 1;
            case 2 -> 2;
            case 3 -> 5;
            case 4 -> 10;
            default -> 20;
        };
    }

    private static String trimTrailingSlash(String s) {
        if (!StringUtils.hasText(s)) return "";
        String t = s.trim();
        return t.endsWith("/") ? t.substring(0, t.length() - 1) : t;
    }

    private static String safe(String s) {
        return s != null ? s : "";
    }

    private static String truncateError(String msg) {
        if (msg == null) return "Email delivery error";
        return msg.length() > 950 ? msg.substring(0, 950) : msg;
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
