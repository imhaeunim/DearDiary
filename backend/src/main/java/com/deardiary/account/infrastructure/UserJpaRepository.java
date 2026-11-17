package com.deardiary.account.infrastructure;

import java.util.Optional;
import java.util.UUID;
import com.deardiary.account.domain.UserEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserJpaRepository extends JpaRepository<UserEntity, UUID> {
	Optional<UserEntity> findByIdAndStatus(UUID id, String status);
	Optional<UserEntity> findByPublicIdAndStatus(String publicId, String status);
	boolean existsByPublicId(String publicId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from UserEntity u where u.id = :id")
	Optional<UserEntity> findByIdForUpdate(@Param("id") UUID id);
}
