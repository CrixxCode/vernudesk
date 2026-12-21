import { Routes } from '@angular/router';

import { requireSignedIn, requireSignedOut } from './auth/auth.guards';
import { LoginPage } from './auth/login.page';
import { AcceptInvitationPage } from './invitations/accept-invitation.page';
import { InvitationsPage } from './invitations/invitations.page';
import { MembersPage } from './organizations/members.page';
import { OrganizationHomePage } from './organizations/organization-home.page';
import { OrganizationPickerPage } from './organizations/organization-picker.page';
import { AuthLayout } from './shared/auth-layout';
import { OrganizationShell } from './shell/organization-shell';

/**
 * One application for every role (VD-014). Guards only choose the screen; the backend authorizes
 * every request. Sign-in, the organization picker and invitations use the full-screen frame;
 * the work inside an organization uses the Application Shell (VD-031, VD-S1-10).
 */
export const routes: Routes = [
  {
    path: 'o/:organizationId',
    component: OrganizationShell,
    canActivate: [requireSignedIn],
    children: [
      { path: '', component: OrganizationHomePage, title: 'Home · VernuDesk' },
      // The pages set a title by role ("Inbox" or "My requests") and the ticket's subject.
      // Loaded on first use, so signing in doesn't download the ticket screens.
      {
        path: 'tickets',
        loadComponent: () => import('./tickets/tickets.page').then((page) => page.TicketsPage),
        title: 'Tickets · VernuDesk',
      },
      {
        path: 'tickets/new',
        loadComponent: () => import('./tickets/new-ticket.page').then((page) => page.NewTicketPage),
        title: 'New ticket · VernuDesk',
      },
      {
        path: 'tickets/:ticketId',
        loadComponent: () => import('./tickets/ticket.page').then((page) => page.TicketPage),
        title: 'Ticket · VernuDesk',
      },
      { path: 'members', component: MembersPage, title: 'Members · VernuDesk' },
      { path: 'invitations', component: InvitationsPage, title: 'Invitations · VernuDesk' },
    ],
  },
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
      { path: 'invitations/accept', component: AcceptInvitationPage, title: 'Invitation · VernuDesk' },
    ],
  },
  { path: '**', redirectTo: '' },
];
