import { avatarToneOf, capabilitiesOf, initialsOf, navigationFor } from './navigation';

describe('navigationFor', () => {
  const paths = (role: Parameters<typeof navigationFor>[0]) =>
    navigationFor(role).flatMap((group) => group.entries.map((entry) => entry.path));

  it('offers Home, Members and Invitations to owners and admins', () => {
    expect(paths('OWNER')).toEqual(['', 'members', 'invitations']);
    expect(paths('ADMIN')).toEqual(['', 'members', 'invitations']);
  });

  it('offers Members but not Invitations to agents', () => {
    expect(paths('AGENT')).toEqual(['', 'members']);
  });

  it('offers only Home to customers, without an empty Organization group', () => {
    expect(navigationFor('CUSTOMER').map((group) => group.label)).toEqual(['Workspace']);
    expect(paths('CUSTOMER')).toEqual(['']);
  });
});

describe('capabilitiesOf', () => {
  it('mirrors permission matrix v1', () => {
    expect(capabilitiesOf('OWNER')).toEqual({
      readMembers: true,
      readInvitations: true,
      manageInvitations: true,
      manageAdmins: true,
    });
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
