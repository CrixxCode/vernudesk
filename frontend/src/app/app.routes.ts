import { Routes } from '@angular/router';

import { requireSignedIn, requireSignedOut } from './auth/auth.guards';
import { LoginPage } from './auth/login.page';
import { AcceptInvitationPage } from './invitations/accept-invitation.page';
import { OrganizationPickerPage } from './organizations/organization-picker.page';
import { AuthLayout } from './shared/auth-layout';

/**
 * One application for every role (VD-014). Guards only choose the screen; the backend authorizes
 * every request. Sign-in, the organization picker and invitations use the full-screen frame;
 * the work inside an organization uses the Application Shell (VD-031, VD-S1-10).
 */
export const routes: Routes = [
  {
    path: 'o/:organizationId',
    // Loaded on first use: signing in doesn't download the shell, its menus or its pages.
    loadComponent: () => import('./shell/organization-shell').then((shell) => shell.OrganizationShell),
    canActivate: [requireSignedIn],
    children: [
      {
        path: '',
        loadComponent: () => import('./organizations/organization-home.page').then((page) => page.OrganizationHomePage),
        title: $localize`Home · VernuDesk`,
      },
      // The pages set a title by role ("Inbox" or "My requests") and the ticket's subject.
      {
        path: 'tickets',
        loadComponent: () => import('./tickets/tickets.page').then((page) => page.TicketsPage),
        title: $localize`Tickets · VernuDesk`,
      },
      {
        path: 'tickets/new',
        loadComponent: () => import('./tickets/new-ticket.page').then((page) => page.NewTicketPage),
        title: $localize`New ticket · VernuDesk`,
      },
      {
        path: 'tickets/:ticketId',
        loadComponent: () => import('./tickets/ticket.page').then((page) => page.TicketPage),
        title: $localize`Ticket · VernuDesk`,
      },
      // Knowledge library (VD-S3-07): "Knowledge" for the staff, "Help articles" for a customer.
      {
        path: 'knowledge',
        loadComponent: () => import('./knowledge/knowledge.page').then((page) => page.KnowledgePage),
        title: $localize`Knowledge · VernuDesk`,
      },
      {
        path: 'knowledge/new',
        loadComponent: () => import('./knowledge/new-article.page').then((page) => page.NewArticlePage),
        title: $localize`New article · VernuDesk`,
      },
      {
        path: 'knowledge/upload',
        loadComponent: () => import('./knowledge/upload-pdf.page').then((page) => page.UploadPdfPage),
        title: $localize`Upload PDF · VernuDesk`,
      },
      {
        path: 'knowledge/:documentId',
        loadComponent: () => import('./knowledge/knowledge-document.page').then((page) => page.KnowledgeDocumentPage),
        title: $localize`Document · VernuDesk`,
      },
      {
        path: 'members',
        loadComponent: () => import('./organizations/members.page').then((page) => page.MembersPage),
        title: $localize`Members · VernuDesk`,
      },
      {
        path: 'invitations',
        loadComponent: () => import('./invitations/invitations.page').then((page) => page.InvitationsPage),
        title: $localize`Invitations · VernuDesk`,
      },
    ],
  },
  {
    path: '',
    component: AuthLayout,
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'organizations' },
      { path: 'login', component: LoginPage, canActivate: [requireSignedOut], title: $localize`Sign in · VernuDesk` },
      {
        path: 'organizations',
        component: OrganizationPickerPage,
        canActivate: [requireSignedIn],
        title: $localize`Organizations · VernuDesk`,
      },
      { path: 'invitations/accept', component: AcceptInvitationPage, title: $localize`Invitation · VernuDesk` },
    ],
  },
  { path: '**', redirectTo: '' },
];
