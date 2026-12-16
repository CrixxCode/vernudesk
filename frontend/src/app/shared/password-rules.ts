import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** Same policy as the backend (identity.AccountRegistration, VD-037): checked again there. */
export const MIN_PASSWORD_LENGTH = 12;
export const MAX_PASSWORD_BYTES = 72;

export const passwordPolicy: ValidatorFn = (control: AbstractControl<string | null>): ValidationErrors | null => {
  const value = control.value ?? '';
  if (!value) {
    return null;
  }
  if ([...value].length < MIN_PASSWORD_LENGTH) {
    return { passwordTooShort: true };
  }
  if (new TextEncoder().encode(value).length > MAX_PASSWORD_BYTES) {
    return { passwordTooLong: true };
  }
  return null;
};

/** Rejects names that are only spaces, which the backend would reject too. */
export const notBlank: ValidatorFn = (control: AbstractControl<string | null>): ValidationErrors | null =>
  control.value && control.value.trim().length === 0 ? { blank: true } : null;
