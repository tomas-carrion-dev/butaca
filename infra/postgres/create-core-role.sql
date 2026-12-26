-- Runs once, when the database is created. The application never connects as a superuser.
\set core_password `cat /run/butaca/core-password`
CREATE ROLE butaca_core LOGIN PASSWORD :'core_password';
ALTER DATABASE butaca OWNER TO butaca_core;
