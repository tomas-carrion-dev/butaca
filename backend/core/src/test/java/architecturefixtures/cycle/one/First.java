package architecturefixtures.cycle.one;

import architecturefixtures.cycle.two.Second;

public record First(Second second) {}
