export const passwordHint =
  'Use 8–24 characters with at least one uppercase letter, one lowercase letter, and one special character (such as ! or @).';

export function newPasswordError(password: string): string {
  // Count Unicode code points like the backend, including spaces.
  const length = [...password].length;
  if (
    length < 8 ||
    length > 24 ||
    !/\p{Lu}/u.test(password) ||
    !/\p{Ll}/u.test(password) ||
    !/[\p{P}\p{S}]/u.test(password)
  ) {
    return passwordHint;
  }
  return '';
}
