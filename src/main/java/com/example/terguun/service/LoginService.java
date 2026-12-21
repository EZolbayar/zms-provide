package com.example.terguun.service;
import java.time.LocalDateTime;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.example.terguun.dto.Login;
import com.example.terguun.model.User;
import com.example.terguun.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;

@Log4j2 
@Service
@RequiredArgsConstructor
public class LoginService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    /**
     * Banker-ийн TBUSERS хүснэгтийг зөвхөн уншина. ISLOGGEDIN, TIMELOGGEDIN зэрэг баганыг Banker өөрөө
     * хэрэглэдэг тул ZMS-ийн нэвтрэлт, гаралт тэнд бичигдэхгүй (User entity нь @Immutable).
     */
    public Login.Response login(Login.Request request) {

        // Нууц үгийг log-д бичихгүй: log.txt-ийг алдаа гарахад гадагш илгээдэг.
        log.info("Attempting login for user: {}", request.getUserId());
        User user = userRepository.findByUserId(request.getUserId())
                .orElseThrow(() -> new IllegalArgumentException("Хэрэглэгч олдсонгүй"));
 
        if (Boolean.TRUE.equals(user.getIsDisabled())) {
            throw new IllegalStateException("Энэ хэрэглэгч түгжигдсэн байна");
        }

        if (!user.getUserCode().equalsIgnoreCase(request.getPassword())) {
            log.warn("Failed login attempt for user: {}", request.getUserId());
            throw new IllegalArgumentException("Нэвтрэх нэр эсвэл нууц үг буруу байна");
        }

        log.info("User logged in successfully: {}", user.getUserId());
        return Login.Response.builder()
                .userId(user.getUserId())
                .userName(user.getUserName())
                .timeLoggedIn(LocalDateTime.now())
                .isAdmin(user.getIsAdmin())
                .build();
    }

    public void logout(String userId) {
        userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Хэрэглэгч олдсонгүй"));
        log.info("User logged out: {}", userId);
    }

}
