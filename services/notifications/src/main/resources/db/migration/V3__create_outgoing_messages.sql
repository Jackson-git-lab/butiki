-- Messages à envoyer (SMS, e-mail) et leur suivi. Le texte rendu n'est jamais stocké.
-- Données personnelles (recipient, fallback_email, variables) : en clair tant que le message attend, effacées
-- à l'état final ; recipient_hash et recipient_hint restent pour le support.

CREATE TABLE notifications.outgoing_messages (
    shop_id             uuid        NOT NULL,
    id                  uuid        NOT NULL,
    source_event_id     uuid        NOT NULL,
    template            text        NOT NULL,
    recipient_role      text        NOT NULL DEFAULT 'CUSTOMER',
    locale              text        NOT NULL,
    channel             text        NOT NULL,
    priority            smallint    NOT NULL DEFAULT 1,
    recipient           text,
    recipient_hash      bytea       NOT NULL,
    recipient_hint      text        NOT NULL,
    fallback_email      text,
    variables           jsonb,
    status              text        NOT NULL DEFAULT 'PENDING',
    attempts            integer     NOT NULL DEFAULT 0,
    next_attempt_at     timestamptz NOT NULL,
    lease_until         timestamptz,
    expires_at          timestamptz NOT NULL,
    provider            text,
    provider_message_id text,
    fallback_used       boolean     NOT NULL DEFAULT false,
    last_error          text,
    sent_at             timestamptz,
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_outgoing_messages PRIMARY KEY (shop_id, id),
    CONSTRAINT uq_outgoing_messages_shop_id_source_event_id_template_recipient_role
        UNIQUE (shop_id, source_event_id, template, recipient_role),
    CONSTRAINT ck_outgoing_messages_status CHECK (status IN ('PENDING', 'SENDING', 'SENT', 'FAILED', 'SKIPPED')),
    CONSTRAINT ck_outgoing_messages_channel CHECK (channel IN ('SMS', 'EMAIL')),
    CONSTRAINT ck_outgoing_messages_locale CHECK (locale IN ('fr', 'en'))
);

-- Exception assumée à « shop_id en tête » (comme l'outbox) : le répartiteur lit toutes les boutiques.
CREATE INDEX ix_outgoing_messages_status_next_attempt_at
    ON notifications.outgoing_messages (status, next_attempt_at)
    WHERE status IN ('PENDING', 'SENDING');

CREATE INDEX ix_outgoing_messages_updated_at ON notifications.outgoing_messages (updated_at)
    WHERE status IN ('SENT', 'FAILED', 'SKIPPED');

CREATE TRIGGER trg_outgoing_messages_updated_at
    BEFORE UPDATE ON notifications.outgoing_messages
    FOR EACH ROW EXECUTE FUNCTION notifications.set_updated_at();

COMMENT ON TABLE notifications.outgoing_messages IS
    'Messages à envoyer au client ou au commerçant, avec leur état d''envoi (relancés par le répartiteur)';
COMMENT ON COLUMN notifications.outgoing_messages.source_event_id IS 'Événement qui a demandé le message';
COMMENT ON COLUMN notifications.outgoing_messages.template IS 'Nom du gabarit (clé de messages_<langue>.properties)';
COMMENT ON COLUMN notifications.outgoing_messages.recipient_role IS 'Destinataire : CUSTOMER ou MERCHANT';
COMMENT ON COLUMN notifications.outgoing_messages.locale IS 'Langue du message : fr ou en';
COMMENT ON COLUMN notifications.outgoing_messages.channel IS 'Canal actuel : SMS ou EMAIL (EMAIL après un repli)';
COMMENT ON COLUMN notifications.outgoing_messages.priority IS '1 transactionnel (envoyé en premier), 9 marketing';
COMMENT ON COLUMN notifications.outgoing_messages.recipient IS 'Numéro E.164 ou adresse e-mail ; NULL une fois le message à l''état final';
COMMENT ON COLUMN notifications.outgoing_messages.recipient_hash IS 'HMAC-SHA256 du destinataire (clé de configuration) ; permet de retrouver ses messages sans le conserver';
COMMENT ON COLUMN notifications.outgoing_messages.recipient_hint IS 'Destinataire masqué, ex. ***78';
COMMENT ON COLUMN notifications.outgoing_messages.fallback_email IS 'Adresse de repli si le SMS échoue ; NULL à l''état final';
COMMENT ON COLUMN notifications.outgoing_messages.variables IS 'Valeurs du gabarit (numéro de commande…) ; NULL à l''état final';
COMMENT ON COLUMN notifications.outgoing_messages.status IS 'PENDING, SENDING (réservé par un répartiteur), SENT, FAILED ou SKIPPED';
COMMENT ON COLUMN notifications.outgoing_messages.attempts IS 'Essais d''envoi comptés sur le canal actuel';
COMMENT ON COLUMN notifications.outgoing_messages.next_attempt_at IS 'Prochain essai possible (délai croissant entre deux essais)';
COMMENT ON COLUMN notifications.outgoing_messages.lease_until IS 'Fin du bail d''un répartiteur : passé ce délai, le message peut être repris';
COMMENT ON COLUMN notifications.outgoing_messages.expires_at IS 'Au-delà, le message n''est plus envoyé (FAILED)';
COMMENT ON COLUMN notifications.outgoing_messages.provider IS 'Fournisseur du dernier essai (orange-ci, smtp, journal…)';
COMMENT ON COLUMN notifications.outgoing_messages.provider_message_id IS 'Identifiant du message chez le fournisseur';
COMMENT ON COLUMN notifications.outgoing_messages.fallback_used IS 'Vrai si le SMS a échoué et que le message est parti par e-mail';
COMMENT ON COLUMN notifications.outgoing_messages.last_error IS 'Dernier échec, code court sans donnée personnelle';
COMMENT ON COLUMN notifications.outgoing_messages.sent_at IS 'Date d''envoi réussi';
