package com.nguyendat.shopee_be.services;

import com.nguyendat.shopee_be.config.JWTTokenHelper;
import com.nguyendat.shopee_be.dto.LoginRequest;
import com.nguyendat.shopee_be.dto.LoginResponse;
import com.nguyendat.shopee_be.dto.RegistrationRequest;
import com.nguyendat.shopee_be.dto.RegistrationResponse;
import com.nguyendat.shopee_be.dto.UserDto;
import com.nguyendat.shopee_be.entities.Role;
import com.nguyendat.shopee_be.entities.User;
import com.nguyendat.shopee_be.repositories.UserDetailRepository;
import com.nguyendat.shopee_be.ultil.VerificationCodeGenerator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Service
public class AuthService {

    private static final Logger logger = LoggerFactory.getLogger(AuthService.class);

    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final long RESEND_INTERVAL_MS = 60_000L;

    private final AuthenticationManager authenticationManager;
    private final UserDetailRepository userDetailRepository;
    private final AuthorityService authorityService;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final JWTTokenHelper jwtTokenHelper;

    public AuthService(
            AuthenticationManager authenticationManager,
            UserDetailRepository userDetailRepository,
            AuthorityService authorityService,
            PasswordEncoder passwordEncoder,
            EmailService emailService,
            JWTTokenHelper jwtTokenHelper) {

        this.authenticationManager = authenticationManager;
        this.userDetailRepository = userDetailRepository;
        this.authorityService = authorityService;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.jwtTokenHelper = jwtTokenHelper;
    }

    // Đăng nhập bằng email và mật khẩu.
    public LoginResponse login(LoginRequest request) {
        String email = normalizeEmail(request.getUserName());
        String password = request.getPassword() == null
                ? ""
                : request.getPassword().toString();

        Authentication authentication;

        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(
                            email,
                            password));
        } catch (DisabledException e) {
            throw new BadCredentialsException("Account is not activated");
        }

        User user = (User) authentication.getPrincipal();

        return LoginResponse.builder()
                .token(jwtTokenHelper.generateToken(user))
                .user(toDto(user))
                .build();
    }

    // Đăng ký mới hoặc hướng tài khoản chưa kích hoạt về màn xác thực.
    @Transactional
    public RegistrationResponse register(RegistrationRequest request) {
        String email = normalizeEmail(request.getEmail());
        String password = request.getPassword() == null
                ? ""
                : request.getPassword().toString();

        if (email.isEmpty() || !email.contains("@")) {
            return response(400, "Email không hợp lệ.");
        }

        if (password.length() < MIN_PASSWORD_LENGTH) {
            return response(
                    400,
                    "Mật khẩu phải có ít nhất "
                            + MIN_PASSWORD_LENGTH + " ký tự.");
        }

        User existing = userDetailRepository.findByEmail(email);

        if (existing != null) {
            if (existing.isEnabled()) {
                return response(
                        400,
                        "Email đã được sử dụng. Vui lòng đăng nhập.");
            }

            // Giữ nguyên mật khẩu và thông tin đã đăng ký lần đầu.
            return response(
                    202,
                    "Tài khoản chưa xác thực. Nhấn Gửi lại mã để tiếp tục.");
        }

        Date now = new Date();

        User user = User.builder()
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .email(email)
                .phoneNumber(request.getPhoneNumber())
                .password(passwordEncoder.encode(password))
                .provider("manual")
                .enabled(false)
                .verificationCode(VerificationCodeGenerator.generateCode())
                .authorities(
                        new ArrayList<>(
                                List.of(authorityService.getRole(Role.USER))))
                .createdOn(now)
                .updatedOn(now)
                .build();

        userDetailRepository.save(user);

        String mailResult = emailService.sendMail(user);
        logger.info("Registered user {} - {}", email, mailResult);

        if (!"Email sent".equals(mailResult)) {
            return response(
                    202,
                    "Đã tạo tài khoản nhưng chưa gửi được email. "
                            + "Vui lòng thử Gửi lại mã sau 60 giây.");
        }

        return response(
                200,
                "Đã gửi mã xác thực. Kiểm tra email của bạn.");
    }

    // Gửi mã mới cho tài khoản chưa kích hoạt.
    @Transactional
    public RegistrationResponse resendVerification(String userName) {
        String email = normalizeEmail(userName);

        if (email.isEmpty() || !email.contains("@")) {
            return response(400, "Email không hợp lệ.");
        }

        User user = userDetailRepository.findByEmail(email);

        if (user == null || user.isEnabled()) {
            return response(
                    400,
                    "Không thể gửi mã cho tài khoản này.");
        }

        Date now = new Date();

        if (user.getUpdatedOn() != null
                && now.getTime() - user.getUpdatedOn().getTime() < RESEND_INTERVAL_MS) {

            return response(
                    400,
                    "Vui lòng chờ 60 giây giữa các lần gửi mã.");
        }

        user.setVerificationCode(VerificationCodeGenerator.generateCode());
        user.setUpdatedOn(now);
        userDetailRepository.save(user);

        String mailResult = emailService.sendMail(user);
        logger.info("Resend verification for {} - {}", email, mailResult);

        if (!"Email sent".equals(mailResult)) {
            return response(
                    400,
                    "Chưa gửi được email. Vui lòng thử lại sau 60 giây.");
        }

        return response(
                200,
                "Đã gửi mã mới. Kiểm tra email và thư Spam.");
    }

    // Kích hoạt tài khoản bằng mã xác thực.
    @Transactional
    public boolean verify(String userName, String code) {
        User user = userDetailRepository.findByEmail(
                normalizeEmail(userName));

        if (user == null
                || user.isEnabled()
                || code == null
                || user.getVerificationCode() == null
                || !user.getVerificationCode().equals(code.trim())) {
            return false;
        }

        user.setEnabled(true);
        user.setVerificationCode(null);
        user.setUpdatedOn(new Date());
        userDetailRepository.save(user);

        return true;
    }

    private static RegistrationResponse response(int code, String message) {
        return RegistrationResponse.builder()
                .code(code)
                .message(message)
                .build();
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim();
    }

    private static UserDto toDto(User user) {
        return UserDto.builder()
                .id(user.getId())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .email(user.getEmail())
                .phoneNumber(user.getPhoneNumber())
                .enabled(user.isEnabled())
                .avatar(user.getAvatar())
                .role(user.getPrimaryRole())
                .build();
    }
}