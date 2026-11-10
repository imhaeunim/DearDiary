package com.deardiary.block.infrastructure;

import java.util.UUID;
import java.util.Optional;
import java.util.List;
import com.deardiary.block.domain.BlockEntity;
import com.deardiary.block.domain.BlockId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BlockJpaRepository extends JpaRepository<BlockEntity, BlockId> {
	@Query("""
		select (count(b) > 0) from BlockEntity b
		where ((b.blockerId = :first and b.blockedId = :second)
		or (b.blockerId = :second and b.blockedId = :first))
		and (b.mode = 'ALL' or :anonymous = true)
		""")
	boolean existsBetween(@Param("first") UUID first, @Param("second") UUID second, @Param("anonymous") boolean anonymous);
	Optional<BlockEntity> findByBlockRefAndBlockerId(UUID blockRef, UUID blockerId);
	List<BlockEntity> findByBlockerId(UUID blockerId);
}
