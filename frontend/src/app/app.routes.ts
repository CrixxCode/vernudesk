import { Routes } from '@angular/router';

import { requireSignedIn, requireSignedOut } from './auth/auth.guards';
import { LoginPage } from './auth/login.page';
import { AcceptInvitationPage } from './invitations/accept-invitation.page';
import { OrganizationHomePage } from './organizations/organization-home.page';
import { OrganizationPickerPage } from './organizations/organization-picker.page';
import { AuthLayout } from './shared/auth-layout';

/**
 * One application for every role (VD-014). Guards only choose the screen; the backend authorizes
 * every request. `/o/:organizationId` is provisional until the Application Shell (VD-S1-10).
 */
export const routes: Routes = [
  {
    path: '',
    component: AuthLayout,
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'organizations' },
      { path: 'login', component: LoginPage, canActivate: [requireSignedOut], title: 'Sign in · VernuDesk' },
      {
        path: 'organizations',
        component: OrganizationPickerPage,
        canActivate: [requireSignedIn],
        title: 'Organizations · VernuDesk',
      },
      {
        path: 'o/:organizationId',
        component: OrganizationHomePage,
        canActivate: [requireSignedIn],
        title: 'VernuDesk',
      },
      { path: 'invitations/accept', component: AcceptInvitationPage, title: 'Invitation · VernuDesk' },
    ],
  },
  { path: '**', redirectTo: '' },
];
