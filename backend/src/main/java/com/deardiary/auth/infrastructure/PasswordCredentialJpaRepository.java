package com.deardiary.auth.infrastructure;

import java.util.Optional;
import java.util.UUID;
import com.deardiary.auth.domain.PasswordCredentialEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PasswordCredentialJpaRepository extends JpaRepository<PasswordCredentialEntity, UUID> {
	Optional<PasswordCredentialEntity> findByLoginId(String loginId);
}
