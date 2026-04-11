package com.example.zsocial.backend.users.repository;

import com.example.zsocial.backend.users.model.Guest;
import com.example.zsocial.backend.users.model.User;
import com.example.zsocial.backend.users.model.UserOAuthToken;
import com.example.zsocial.backend.users.model.enums.ProviderType;
import com.example.zsocial.backend.users.model.enums.RoleType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TokenRepositoryTest {

    @Autowired
    private TokenRepository tokenRepository;

    @Autowired
    private TestEntityManager entityManager;

    private User savedUser;

    @BeforeEach
    void setUp() {
        Guest user = Guest.builder()
                .username("tokenuser")
                .email("token@repo.com")
                .role(RoleType.GUEST)
                .followerCount(0L)
                .followingCount(0L)
                .build();
        savedUser = entityManager.persistAndFlush(user);

        UserOAuthToken token = new UserOAuthToken();
        token.setUser(savedUser);
        token.setProvider(ProviderType.GOOGLE);
        token.setAccessToken("dummy_access_token");
        entityManager.persistAndFlush(token);
    }

    @Test
    void findByUserIdAndProvider_ExistingToken_ReturnsToken() {
        // Act
        Optional<UserOAuthToken> found = tokenRepository.findByUserIdAndProvider(savedUser.getId(), ProviderType.GOOGLE);

        // Assert
        assertThat(found).isPresent();
        assertThat(found.get().getProvider()).isEqualTo(ProviderType.GOOGLE);
        assertThat(found.get().getAccessToken()).isEqualTo("dummy_access_token");
        assertThat(found.get().getUser().getId()).isEqualTo(savedUser.getId());
    }

    @Test
    void findByUserIdAndProvider_NonExistingUser_ReturnsEmpty() {
        // Act
        Optional<UserOAuthToken> found = tokenRepository.findByUserIdAndProvider(999L, ProviderType.GOOGLE);

        // Assert
        assertThat(found).isEmpty();
    }
}
