package ci.butiki.identity.admin;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlatformRoleChangeRepository extends JpaRepository<PlatformRoleChange, UUID> {}
