-- Comptes supprimés (rejoués après une restauration) et demandes encore en cours (signalées seulement).
select 'compte ' || account_id from identity.privacy_requests where status = 'COMPLETED'
union
select 'en-cours ' || account_id from identity.privacy_requests where status in ('REQUESTED', 'RUNNING')
order by 1
