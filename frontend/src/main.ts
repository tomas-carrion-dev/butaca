import { bootstrapApplication } from '@angular/platform-browser';
import { appConfig } from './app/app.config';
import { App } from './app/app';
import { SILENT_LOGIN_PATH, createUserManager } from './app/core/auth/user-manager';

// Keycloak answers here, inside a hidden frame. It only passes the answer to the page around it
const start =
  window.location.pathname === SILENT_LOGIN_PATH
    ? createUserManager().signinSilentCallback()
    : bootstrapApplication(App, appConfig);

// Only the message: the error of a login can carry its code
start.catch((err: unknown) => console.error(err instanceof Error ? err.message : 'Unknown error'));
