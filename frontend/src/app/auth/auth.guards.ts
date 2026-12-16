import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { AuthService } from './auth.service';

/**
 * Navigation only: these guards make the app go to the right screen, but every request is still
 * authorized by the backend (VD-017). Hiding a screen protects nothing by itself.
 */
export const requireSignedIn: CanActivateFn = (_route, state) => {
  if (inject(AuthService).signedIn()) {
    return true;
  }
  return inject(Router).createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
};

export const requireSignedOut: CanActivateFn = () =>
  inject(AuthService).signedIn() ? inject(Router).createUrlTree(['/organizations']) : true;
