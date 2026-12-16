import { parseInvitationFragment } from './invitations.service';

const ORGANIZATION = '01a25d08-b68e-7c42-b1c9-7b919407a02e';
const TOKEN = 'SnwJBgsLf_ujMuHfmJ8V8nuEVFqZYgRxTNc7qF2tVwI';

describe('parseInvitationFragment', () => {
  it('reads the organization and the token, with or without the leading #', () => {
    const expected = { organizationId: ORGANIZATION, token: TOKEN };
    expect(parseInvitationFragment(`organization=${ORGANIZATION}&token=${TOKEN}`)).toEqual(expected);
    expect(parseInvitationFragment(`#token=${TOKEN}&organization=${ORGANIZATION}`)).toEqual(expected);
  });

  it.each([
    ['no fragment', null],
    ['an empty fragment', ''],
    ['a missing token', `organization=${ORGANIZATION}`],
    ['a missing organization', `token=${TOKEN}`],
    ['an organization that is not a UUID', `organization=demo&token=${TOKEN}`],
    ['a truncated token', `organization=${ORGANIZATION}&token=${TOKEN.slice(1)}`],
    ['a token with other characters', `organization=${ORGANIZATION}&token=${TOKEN.slice(1)}+`],
  ])('rejects %s', (_case, fragment) => {
    expect(parseInvitationFragment(fragment)).toBeNull();
  });
});
