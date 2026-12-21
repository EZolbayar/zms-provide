package com.example.terguun.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.apache.logging.log4j.Level;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.example.terguun.LogCapture;
import com.example.terguun.dto.Login;
import com.example.terguun.model.User;
import com.example.terguun.repository.UserRepository;

/**
 * Нэвтрэлтийн үед нууц үг log-д орохгүйг шалгана. log.txt-ийг алдаа гарахад гадагш илгээдэг тул
 * буруу оруулсан болон зөв нууц үгийн аль аль нь тэнд байх ёсгүй. Мөн нэвтрэх, гарахад Banker-ийн TBUSERS
 * хүснэгтийг зөвхөн уншиж, юу ч бичихгүйг шалгана.
 */
class LoginServiceTest {

    private static final String USER_ID = "test-user";
    private static final String CORRECT_PASSWORD = "Zov-Kod-77";
    private static final String WRONG_PASSWORD = "Buruu-Nuuts-99";

    private final UserRepository userRepository = mock(UserRepository.class);
    private User user;
    private final LoginService service = new LoginService(userRepository, mock(PasswordEncoder.class));

    @BeforeEach
    void setUp() {
        user = User.builder().userId(USER_ID).userName("Тест").userCode(CORRECT_PASSWORD).build();
        when(userRepository.findByUserId(USER_ID)).thenReturn(Optional.of(user));
    }

    @Test
    void failedLoginLogsUserButNeitherPassword() {
        try (LogCapture logs = new LogCapture(LoginService.class, Level.DEBUG)) {
            assertThatThrownBy(() -> service.login(request(WRONG_PASSWORD)))
                    .isInstanceOf(IllegalArgumentException.class);

            assertThat(logs.text())
                    .contains("Failed login attempt for user: " + USER_ID)
                    .doesNotContain(WRONG_PASSWORD)
                    .doesNotContain(CORRECT_PASSWORD);
        }
    }

    @Test
    void successfulLoginDoesNotLogPassword() {
        try (LogCapture logs = new LogCapture(LoginService.class, Level.DEBUG)) {
            Login.Response response = service.login(request(CORRECT_PASSWORD));

            assertThat(response.getUserId()).isEqualTo(USER_ID);
            assertThat(logs.text())
                    .contains("User logged in successfully: " + USER_ID)
                    .doesNotContain(CORRECT_PASSWORD);
        }
    }

    @Test
    void loginOnlyReadsBankerUsersTable() {
        Login.Response response = service.login(request(CORRECT_PASSWORD));

        assertThat(response.getTimeLoggedIn()).isNotNull();
        verify(userRepository).findByUserId(USER_ID);
        verifyNoMoreInteractions(userRepository);
        assertThat(user.getIsLoggedIn()).isNull();
        assertThat(user.getTimeLoggedIn()).isNull();
    }

    @Test
    void logoutOnlyReadsBankerUsersTable() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        service.logout(USER_ID);

        verify(userRepository).findById(USER_ID);
        verifyNoMoreInteractions(userRepository);
        assertThat(user.getTimeLoggedOut()).isNull();
    }

    @Test
    void toStringOmitsPasswords() {
        assertThat(request(WRONG_PASSWORD).toString()).contains(USER_ID).doesNotContain(WRONG_PASSWORD);
        assertThat(User.builder().userId(USER_ID).userCode(CORRECT_PASSWORD).build().toString())
                .contains(USER_ID)
                .doesNotContain(CORRECT_PASSWORD);
    }

    private static Login.Request request(String password) {
        return Login.Request.builder().userId(USER_ID).password(password).build();
    }
}
