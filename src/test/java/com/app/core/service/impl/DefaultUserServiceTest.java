package com.app.core.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.app.core.entity.model.UserModel;
import com.app.core.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class DefaultUserServiceTest {

	@Mock
	private UserRepository userRepository;

	@Mock
	private PasswordEncoder passwordEncoder;

	@InjectMocks
	private DefaultUserService userService;

	@Test
	void saveEncodesPasswordBeforePersistingUser() {
		UserModel user = UserModel.builder()
				.username("new.user")
				.password("plain-password")
				.build();
		when(passwordEncoder.encode("plain-password")).thenReturn("encoded-password");
		when(userRepository.save(any(UserModel.class))).thenAnswer(invocation -> invocation.getArgument(0));

		UserModel saved = userService.save(user);

		assertThat(saved.getPassword()).isEqualTo("encoded-password");
		verify(passwordEncoder).encode("plain-password");
		verify(userRepository).save(user);
	}

	@Test
	void updateEncodesNewPasswordAndDoesNotChangeUsername() {
		UUID id = UUID.randomUUID();
		UserModel existing = UserModel.builder()
				.id(id)
				.username("original.user")
				.password("old-encoded-password")
				.build();
		UserModel update = UserModel.builder()
				.username("attempted.username.change")
				.firstname("Updated")
				.lastname("User")
				.password("new-plain-password")
				.email("updated@example.com")
				.build();
		when(userRepository.findById(id)).thenReturn(Optional.of(existing));
		when(passwordEncoder.encode("new-plain-password")).thenReturn("new-encoded-password");
		when(userRepository.save(existing)).thenReturn(existing);

		UserModel updated = userService.update(update, id);

		assertThat(updated.getUsername()).isEqualTo("original.user");
		assertThat(updated.getPassword()).isEqualTo("new-encoded-password");
		assertThat(updated.getFirstname()).isEqualTo("Updated");
		assertThat(updated.getLastname()).isEqualTo("User");
		assertThat(updated.getEmail()).isEqualTo("updated@example.com");
		verify(passwordEncoder).encode("new-plain-password");
		verify(userRepository).save(existing);
	}
}
