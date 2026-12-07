package ci.butiki.identity.account;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExternalLoginRepository extends JpaRepository<ExternalLogin, ExternalLogin.Id> {}
