package com.example.zsocial.backend.users.repository;

import com.example.zsocial.backend.users.model.Guest;
import com.example.zsocial.backend.users.model.User;
import com.example.zsocial.backend.users.model.enums.RoleType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TestEntityManager entityManager;

    private User savedUser;

    @BeforeEach
    void setUp() {
        Guest user = Guest.builder()
                .username("testrepo")
                .email("test@repo.com")
                .fullName("Test Repo")
                .role(RoleType.GUEST)
                .followerCount(0L)
                .followingCount(0L)
                .build();
        savedUser = entityManager.persistAndFlush(user);
    }

    @Test
    void findByUsername_ExistingUsername_ReturnsUser() {
        // Act
        Optional<User> found = userRepository.findByUsername("testrepo");

        // Assert
        assertThat(found).isPresent();
        assertThat(found.get().getUsername()).isEqualTo("testrepo");
    }

    @Test
    void findByUsername_NonExistingUsername_ReturnsEmpty() {
        // Act
        Optional<User> found = userRepository.findByUsername("unknown");

        // Assert
        assertThat(found).isEmpty();
    }

    @Test
    void findByEmail_ExistingEmail_ReturnsUser() {
        // Act
        Optional<User> found = userRepository.findByEmail("test@repo.com");

        // Assert
        assertThat(found).isPresent();
        assertThat(found.get().getEmail()).isEqualTo("test@repo.com");
    }

    @Test
    void findByFullNameContaining_KeywordExists_ReturnsPagedUsers() {
        // Act
        Page<User> page = userRepository.findByFullNameContaining("Test", PageRequest.of(0, 10));

        // Assert
        assertThat(page.getContent()).isNotEmpty();
        assertThat(page.getContent().get(0).getFullName()).contains("Test");
    }

    @Test
    void findUserProfileById_ExistingId_ReturnsUser() {
        // Act
        Optional<User> found = userRepository.findUserProfileById(savedUser.getId());

        // Assert
        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(savedUser.getId());
    }

    @Test
    void incrementFollowingCount_ValidId_IncrementsCount() {
        // Act
        userRepository.incrementFollowingCount(savedUser.getId());
        entityManager.clear();

        // Assert
        User updated = entityManager.find(User.class, savedUser.getId());
        assertThat(updated.getFollowingCount()).isEqualTo(1L);
    }

    @Test
    void decrementFollowingCount_ValidId_DecrementsCount() {
        // Arrange
        savedUser.setFollowingCount(5L);
        entityManager.persistAndFlush(savedUser);

        // Act
        userRepository.decrementFollowingCount(savedUser.getId());
        entityManager.clear();

        // Assert
        User updated = entityManager.find(User.class, savedUser.getId());
        assertThat(updated.getFollowingCount()).isEqualTo(4L);
    }

    @Test
    void incrementFollowerCount_ValidId_IncrementsCount() {
        // Act
        userRepository.incrementFollowerCount(savedUser.getId());
        entityManager.clear();

        // Assert
        User updated = entityManager.find(User.class, savedUser.getId());
        assertThat(updated.getFollowerCount()).isEqualTo(1L);
    }

    @Test
    void decrementFollowerCount_ValidId_DecrementsCount() {
        // Arrange
        savedUser.setFollowerCount(2L);
        entityManager.persistAndFlush(savedUser);

        // Act
        userRepository.decrementFollowerCount(savedUser.getId());
        entityManager.clear();

        // Assert
        User updated = entityManager.find(User.class, savedUser.getId());
        assertThat(updated.getFollowerCount()).isEqualTo(1L);
    }
}
