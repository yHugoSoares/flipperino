-- Headless market report. Run with:
--   docker compose exec -T db psql -U flipperino -d flipperino -f /dev/stdin < backend/scripts/market_report.sql
-- or:
--   docker compose exec -T db psql -U flipperino -d flipperino -c "$(cat backend/scripts/market_report.sql)"

\echo '== category coverage: active BINs and sold BINs (7d) =='
WITH act AS (
    SELECT f.category, count(*) AS active
    FROM auctions a
    JOIN item_features f ON f.auction_id = a.auction_id
    WHERE a.status = 'active' AND a.bin AND a.starting_bid > 0
    GROUP BY f.category
), sold AS (
    SELECT f.category, count(*) AS sold_7d
    FROM sales s
    JOIN item_features f ON f.auction_id = s.auction_id
    WHERE s.bin AND s.sold_at > now() - interval '7 days'
    GROUP BY f.category
)
SELECT coalesce(act.category, sold.category) AS category,
       coalesce(active, 0) AS active_bins,
       coalesce(sold_7d, 0) AS sold_7d
FROM act
FULL JOIN sold ON sold.category = act.category
ORDER BY sold_7d DESC, active_bins DESC;

\echo '== realized spread per feature cohort (active floor vs sold median) =='
WITH act AS (
    SELECT f.feature_hash, min(a.starting_bid) AS buy
    FROM auctions a
    JOIN item_features f ON f.auction_id = a.auction_id
    WHERE a.status = 'active' AND a.bin AND a.starting_bid > 0
    GROUP BY f.feature_hash
), sold AS (
    SELECT f.feature_hash,
           percentile_cont(0.5) WITHIN GROUP (ORDER BY s.price) AS resale,
           count(*) AS n
    FROM sales s
    JOIN item_features f ON f.auction_id = s.auction_id
    WHERE s.bin AND s.sold_at > now() - interval '7 days'
    GROUP BY f.feature_hash
), cat AS (
    SELECT feature_hash, min(category) AS category
    FROM item_features
    GROUP BY feature_hash
)
SELECT cat.category,
       count(*) AS cohorts,
       percentile_cont(0.50) WITHIN GROUP (
           ORDER BY (sold.resale - act.buy) / act.buy
       ) AS spread_p50,
       percentile_cont(0.75) WITHIN GROUP (
           ORDER BY (sold.resale - act.buy) / act.buy
       ) AS spread_p75,
       sum(sold.n) AS sold_7d
FROM act
JOIN sold USING (feature_hash)
JOIN cat USING (feature_hash)
WHERE act.buy > 0
GROUP BY cat.category
ORDER BY sold_7d DESC;

\echo '== most traded item families (7d sold BINs) =='
SELECT f.item_id,
       count(*) AS sold_7d,
       percentile_cont(0.5) WITHIN GROUP (ORDER BY s.price)::bigint AS median_sold,
       min(s.price) AS low_sold,
       max(s.price) AS high_sold
FROM sales s
JOIN item_features f ON f.auction_id = s.auction_id
WHERE s.bin AND s.sold_at > now() - interval '7 days'
GROUP BY f.item_id
ORDER BY sold_7d DESC
LIMIT 25;

\echo '== margins worth trusting: share of cohorts above a 10% gross spread =='
WITH act AS (
    SELECT f.feature_hash, min(a.starting_bid) AS buy
    FROM auctions a
    JOIN item_features f ON f.auction_id = a.auction_id
    WHERE a.status = 'active' AND a.bin AND a.starting_bid > 0
    GROUP BY f.feature_hash
), sold AS (
    SELECT f.feature_hash,
           percentile_cont(0.5) WITHIN GROUP (ORDER BY s.price) AS resale,
           count(*) AS n
    FROM sales s
    JOIN item_features f ON f.auction_id = s.auction_id
    WHERE s.bin AND s.sold_at > now() - interval '7 days'
    GROUP BY f.feature_hash
), cat AS (
    SELECT feature_hash, min(category) AS category
    FROM item_features
    GROUP BY feature_hash
), spreads AS (
    SELECT cat.category,
           (sold.resale - act.buy) / act.buy AS spread,
           sold.n
    FROM act
    JOIN sold USING (feature_hash)
    JOIN cat USING (feature_hash)
    WHERE act.buy > 0
)
SELECT category,
       count(*) AS cohorts,
       sum(n) AS sold_7d,
       round(100.0 * count(*) FILTER (WHERE spread >= 0.10) / count(*), 1) AS pct_over_10,
       round(100.0 * count(*) FILTER (WHERE spread >= 0.25) / count(*), 1) AS pct_over_25
FROM spreads
GROUP BY category
ORDER BY sold_7d DESC;
