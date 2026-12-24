package architecturefixtures.domain;

import architecturefixtures.infrastructure.SqlAdapter;

record DomainUsingInfrastructure(SqlAdapter adapter) {}
