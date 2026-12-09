-- Comme en production (infra/dev/postgres/init-databases.sh) : l'application se connecte avec un utilisateur
-- propriétaire de sa base, mais pas superutilisateur. Un superutilisateur ignorerait la Row-Level Security.
CREATE ROLE commerce LOGIN PASSWORD 'commerce';
ALTER DATABASE test OWNER TO commerce;
