package ci.butiki.identity.session;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SessionRepository extends JpaRepository<Session, UUID> {

    List<Session> findByAccountIdAndRevokedAtIsNull(UUID accountId);

    /** Les jetons des sessions supprimées partent avec elles (ON DELETE CASCADE). */
    @Modifying
    @Query("delete from Session s where s.expiresAt < :now")
    int deleteExpired(@Param("now") Instant now);
}
