import { avatarToneOf, capabilitiesOf, initialsOf, knowledgeLabel, navigationFor, newTicketLabel, ticketsLabel } from './navigation';

describe('navigationFor', () => {
  const paths = (role: Parameters<typeof navigationFor>[0]) =>
    navigationFor(role).flatMap((group) => group.entries.map((entry) => entry.path));

  const labels = (role: Parameters<typeof navigationFor>[0]) =>
    navigationFor(role).flatMap((group) => group.entries.map((entry) => entry.label));

  it('offers Home, the Inbox, Knowledge, Members and Invitations to owners and admins', () => {
    expect(paths('OWNER')).toEqual(['', 'tickets', 'knowledge', 'members', 'invitations']);
    expect(paths('ADMIN')).toEqual(['', 'tickets', 'knowledge', 'members', 'invitations']);
    expect(labels('OWNER')).toEqual(['Home', 'Inbox', 'Knowledge', 'Members', 'Invitations']);
  });

  it('offers Members but not Invitations to agents', () => {
    expect(paths('AGENT')).toEqual(['', 'tickets', 'knowledge', 'members']);
  });

  it('offers Home, My requests and Help articles to customers, without an empty Organization group', () => {
    expect(navigationFor('CUSTOMER').map((group) => group.label)).toEqual(['Workspace']);
    expect(paths('CUSTOMER')).toEqual(['', 'tickets', 'knowledge']);
    expect(labels('CUSTOMER')).toEqual(['Home', 'My requests', 'Help articles']);
  });

  it('names the knowledge section by role', () => {
    expect(knowledgeLabel('ADMIN')).toBe('Knowledge');
    expect(knowledgeLabel('AGENT')).toBe('Knowledge');
    expect(knowledgeLabel('CUSTOMER')).toBe('Help articles');
  });

  it('names the ticket section and its primary action by role', () => {
    expect([ticketsLabel('AGENT'), newTicketLabel('AGENT')]).toEqual(['Inbox', 'New ticket']);
    expect([ticketsLabel('CUSTOMER'), newTicketLabel('CUSTOMER')]).toEqual(['My requests', 'New request']);
  });
});

describe('capabilitiesOf', () => {
  it('mirrors permission matrix v1', () => {
    expect(capabilitiesOf('OWNER')).toEqual({
      readMembers: true,
      readInvitations: true,
      manageInvitations: true,
      manageAdmins: true,
      workTickets: true,
      manageKnowledge: true,
      readInternalKnowledge: true,
    });
    expect(capabilitiesOf('AGENT').workTickets).toBe(true);
    expect(capabilitiesOf('ADMIN').manageKnowledge).toBe(true);
    expect(capabilitiesOf('AGENT').manageKnowledge).toBe(false);
    expect(capabilitiesOf('AGENT').readInternalKnowledge).toBe(true);
    expect(capabilitiesOf('CUSTOMER').manageKnowledge).toBe(false);
    expect(capabilitiesOf('CUSTOMER').readInternalKnowledge).toBe(false);
    expect(capabilitiesOf('CUSTOMER').workTickets).toBe(false);
    expect(capabilitiesOf('ADMIN').manageAdmins).toBe(false);
    expect(capabilitiesOf('ADMIN').manageInvitations).toBe(true);
    expect(capabilitiesOf('AGENT').readInvitations).toBe(false);
    expect(capabilitiesOf('CUSTOMER').readMembers).toBe(false);
  });
});

describe('initialsOf', () => {
  it('takes two letters from one or two words', () => {
    expect(initialsOf('Northwind Support')).toBe('NS');
    expect(initialsOf('  ana  maría lópez ')).toBe('AM');
    expect(initialsOf('Lumen')).toBe('LU');
    expect(initialsOf('')).toBe('?');
    expect(initialsOf(undefined)).toBe('?');
  });
});

describe('avatarToneOf', () => {
  it('gives the same name the same tint, one of four', () => {
    expect(avatarToneOf('Demo Owner')).toBe(avatarToneOf('Demo Owner'));
    const tones = new Set(['Ana', 'Ben', 'Carla', 'Diego', 'Elif', 'Femi', 'Gus'].map(avatarToneOf));
    expect([...tones].every((tone) => tone >= 0 && tone < 4)).toBe(true);
    expect(tones.size).toBeGreaterThan(1);
    expect(avatarToneOf(undefined)).toBe(0);
  });
});
