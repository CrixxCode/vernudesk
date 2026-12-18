import { FormGroup } from '@angular/forms';

/**
 * Moves focus to the first invalid field of `form` (in declaration order, which follows the
 * screen) after a submit that failed validation, so keyboard and screen reader users land on
 * what needs fixing. Reads the form's state, not CSS classes, so it doesn't wait for a render.
 */
export function focusFirstInvalid(container: HTMLElement, form: FormGroup): void {
  const name = Object.keys(form.controls).find((key) => form.controls[key].invalid);
  if (name) {
    container.querySelector<HTMLElement>(`[formcontrolname="${name}"]`)?.focus();
  }
}
