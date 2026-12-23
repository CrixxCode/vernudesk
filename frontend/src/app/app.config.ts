import { provideHttpClient, withInterceptors, withXsrfConfiguration } from '@angular/common/http';
import { ApplicationConfig, LOCALE_ID, inject, provideAppInitializer, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter, withComponentInputBinding } from '@angular/router';

import { routes } from './app.routes';
import { AuthService } from './auth/auth.service';
import { sessionExpiredInterceptor } from './auth/session-expired.interceptor';
import { activeLocale } from './i18n/language';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes, withComponentInputBinding()),
    // Dates and numbers follow the interface language chosen before bootstrap (ADR-0012).
    { provide: LOCALE_ID, useFactory: activeLocale },
    // Same origin (dev proxy): HttpClient copies the XSRF-TOKEN cookie into X-XSRF-TOKEN (ADR-0005).
    provideHttpClient(
      withXsrfConfiguration({ cookieName: 'XSRF-TOKEN', headerName: 'X-XSRF-TOKEN' }),
      withInterceptors([sessionExpiredInterceptor]),
    ),
    provideAppInitializer(() => inject(AuthService).initialize()),
  ],
};
