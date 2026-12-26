package architecturefixtures.application;

import java.sql.Connection;

record ApplicationUsingSql(Connection connection) {}
