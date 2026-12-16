import { FormControl } from '@angular/forms';

import { MIN_PASSWORD_LENGTH, notBlank, passwordPolicy } from './password-rules';

describe('passwordPolicy', () => {
  const check = (value: string) => passwordPolicy(new FormControl(value));

  it('leaves empty values to the required validator', () => {
    expect(check('')).toBeNull();
  });

  it('rejects passwords shorter than the minimum', () => {
    expect(check('a'.repeat(MIN_PASSWORD_LENGTH - 1))).toEqual({ passwordTooShort: true });
    expect(check('a'.repeat(MIN_PASSWORD_LENGTH))).toBeNull();
  });

  it('counts characters, not UTF-16 units, for the minimum', () => {
    expect(check('😀'.repeat(MIN_PASSWORD_LENGTH - 1))).toEqual({ passwordTooShort: true });
  });

  it('rejects passwords over 72 UTF-8 bytes, like the backend', () => {
    expect(check('a'.repeat(72))).toBeNull();
    expect(check('a'.repeat(73))).toEqual({ passwordTooLong: true });
    // 'ñ' takes two bytes: 37 of them are 74 bytes but only 37 characters.
    expect(check('ñ'.repeat(37))).toEqual({ passwordTooLong: true });
  });
});

describe('notBlank', () => {
  it('rejects names made only of spaces', () => {
    expect(notBlank(new FormControl('   '))).toEqual({ blank: true });
    expect(notBlank(new FormControl(' Ana '))).toBeNull();
    expect(notBlank(new FormControl(''))).toBeNull();
  });
});
