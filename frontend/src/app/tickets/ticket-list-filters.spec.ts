import {
  apiQueryOf,
  defaultFilters,
  filtersFrom,
  isDefault,
  matchIn,
  queryParamsOf,
} from './ticket-list-filters';

describe('ticket list filters', () => {
  it('start the staff on open tickets and a customer on all their requests', () => {
    expect(filtersFrom({}, true)).toEqual({ status: 'OPEN', assignee: 'ANYONE', q: '', page: 1 });
    expect(filtersFrom({}, false)).toEqual({ status: 'ALL', assignee: 'ANYONE', q: '', page: 1 });
  });

  it('read the address and fall back to the default for what the API would refuse', () => {
    expect(
      filtersFrom({ status: 'RESOLVED', assignee: 'ME', q: 'printer', page: '3' }, true),
    ).toEqual({
      status: 'RESOLVED',
      assignee: 'ME',
      q: 'printer',
      page: 3,
    });
    expect(filtersFrom({ status: 'open', assignee: 'someone', page: '0' }, true)).toEqual(
      defaultFilters(true),
    );
    expect(filtersFrom({ page: '2.5' }, true).page).toBe(1);
    expect(filtersFrom({ page: '-1' }, true).page).toBe(1);
    expect(filtersFrom({ q: 'x'.repeat(250) }, true).q).toHaveLength(200);
    expect(filtersFrom({ status: ['NEW', 'CLOSED'] }, true).status).toBe('NEW');
  });

  it('ignore an assignee filter for a customer', () => {
    expect(filtersFrom({ assignee: 'UNASSIGNED' }, false).assignee).toBe('ANYONE');
    expect(
      apiQueryOf({ ...defaultFilters(false), assignee: 'ME' }, false).assignee,
    ).toBeUndefined();
  });

  it('leave the defaults out of the address', () => {
    expect(queryParamsOf(defaultFilters(true), true)).toEqual({
      status: null,
      assignee: null,
      q: null,
      page: null,
    });
    expect(
      queryParamsOf({ status: 'ALL', assignee: 'UNASSIGNED', q: 'pdf', page: 2 }, true),
    ).toEqual({
      status: 'ALL',
      assignee: 'UNASSIGNED',
      q: 'pdf',
      page: 2,
    });
    expect(queryParamsOf({ ...defaultFilters(false), status: 'OPEN' }, false)['status']).toBe(
      'OPEN',
    );
    expect(queryParamsOf({ ...defaultFilters(true), q: '   ' }, true)['q']).toBeNull();
  });

  it('always send the status to the API and count its pages from 0', () => {
    expect(apiQueryOf(defaultFilters(true), true)).toEqual({
      status: 'OPEN',
      assignee: undefined,
      q: undefined,
      page: 0,
      size: 25,
    });
    expect(apiQueryOf({ status: 'ALL', assignee: 'ME', q: ' pdf ', page: 3 }, true)).toEqual({
      status: 'ALL',
      assignee: 'ME',
      q: ' pdf ',
      page: 2,
      size: 25,
    });
  });

  it('know when nothing was changed', () => {
    expect(isDefault(defaultFilters(true), true)).toBe(true);
    expect(isDefault({ ...defaultFilters(true), page: 3 }, true)).toBe(true);
    expect(isDefault({ ...defaultFilters(true), status: 'ALL' }, true)).toBe(false);
    expect(isDefault({ ...defaultFilters(false), status: 'ALL' }, false)).toBe(true);
    expect(isDefault({ ...defaultFilters(true), q: 'pdf' }, true)).toBe(false);
  });

  it('find the search in the subject as the server does', () => {
    expect(matchIn('Cannot download the PDF', '  pdf ')).toEqual([
      'Cannot download the ',
      'PDF',
      '',
    ]);
    expect(matchIn('100% discount', '100%')).toEqual(['', '100%', ' discount']);
    expect(matchIn('Printer offline', 'scanner')).toBeNull();
    expect(matchIn('Printer offline', '  ')).toBeNull();
  });
});
