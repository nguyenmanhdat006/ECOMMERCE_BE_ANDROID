package com.nguyendat.shopee_be.services;

import com.nguyendat.shopee_be.entities.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;
    private final String sender;

    public EmailService(
            JavaMailSender mailSender,
            @Value("${spring.mail.username}") String sender) {
        this.mailSender = mailSender;
        this.sender = sender;
    }

    public String sendMail(User user) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(sender);
            message.setTo(user.getEmail());
            message.setSubject("Verify your email");
            message.setText(
                    "Xin chào,\n\n"
                            + "Mã xác thực ShopEase của bạn là: "
                            + user.getVerificationCode()
                            + "\n\nVui lòng nhập mã trên ứng dụng.");

            mailSender.send(message);
            return "Email sent";
        } catch (Exception e) {
            // Không ghi mật khẩu hoặc mã xác thực vào log.
            logger.error("Không gửi được email xác thực: {}",
                    e.getClass().getSimpleName());
            return "Error while Sending Mail";
        }
    }
}