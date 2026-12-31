-- Clients effacés, boutiques effacées (purgee) et boutiques fermées pas encore effacées (fermee).
select 'client ' || shop_id || ' ' || shop_customer_id from orders.customer_erasures
union all
select case when purged_at is null then 'fermee ' else 'purgee ' end || id || ' '
       || to_char(closed_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"')
from shop.shops
where status = 'CLOSED'
order by 1
