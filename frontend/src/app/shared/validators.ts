import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** At most two decimals, like the services' @Digits(fraction = 2). */
export const moneyAmount: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const value = control.value;
  if (value === null || value === undefined || value === '') {
    return null;
  }
  return /^\d+(\.\d{1,2})?$/.test(String(value)) ? null : { money: true };
};

export const UUID_PATTERN =
  /^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/;
