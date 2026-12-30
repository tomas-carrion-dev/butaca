/**
 * What every service with an API needs once: the token of Keycloak, the current account, the errors and the
 * correlation id. A service declares who can call its endpoints with {@link com.butaca.web.Permissions}.
 * Whatever nobody declares is rejected.
 */
@NullMarked
package com.butaca.web;

import org.jspecify.annotations.NullMarked;
