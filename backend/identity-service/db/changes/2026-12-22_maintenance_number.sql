-- The switch "maintenance" is a number now, 0 or 1, like payment.enabled (D106). The column is JSON, so the old value is
-- compared as JSON: false is not the text 'false'.
UPDATE setting SET value = '0' WHERE name = 'maintenance' AND value = CAST('false' AS JSON);
UPDATE setting SET value = '1' WHERE name = 'maintenance' AND value = CAST('true' AS JSON);
