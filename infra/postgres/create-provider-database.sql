-- Runs on every start and creates only what is missing.
\set provider_password `cat /run/butaca/provider-password`
SELECT format('CREATE ROLE butaca_provider LOGIN PASSWORD %L', :'provider_password')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'butaca_provider') \gexec
SELECT 'CREATE DATABASE butaca_provider OWNER butaca_provider'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'butaca_provider') \gexec
-- By default every role can connect to every database. The simulator is another company
REVOKE CONNECT ON DATABASE butaca, butaca_provider FROM PUBLIC;
