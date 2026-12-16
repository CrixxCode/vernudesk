import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { tap } from 'rxjs';

import { AuthService } from './auth.service';

/**
 * A 401 from an API that needs a session means the session expired: forget the account and go
 * to sign-in, coming back afterwards. Authentication and invitation endpoints answer 401 as part
 * of their own flow, so their callers handle it.
 */
export const sessionExpiredInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return next(request).pipe(
    tap({
      error: (error: unknown) => {
        const ownFlow = request.url.startsWith('/api/auth/') || request.url.startsWith('/api/invitations/');
        if (error instanceof HttpErrorResponse && error.status === 401 && !ownFlow && auth.signedIn()) {
          auth.sessionEnded();
          void router.navigate(['/login'], { queryParams: { returnUrl: router.url } });
        }
      },
    }),
  );
};
