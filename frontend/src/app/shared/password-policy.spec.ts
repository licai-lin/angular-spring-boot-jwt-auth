import { expect, it } from 'vitest';
import { newPasswordError } from './password-policy';

it.each([7, 8, 24, 25])('checks a password with %i Unicode code points', (length) => {
  const password = 'Aa' + '🌏'.repeat(length - 2);
  expect(newPasswordError(password) === '').toBe(length === 8 || length === 24);
});

it.each(['abcdefgh', 'ABCDEFGH', '12345678', '!!!!!!!!', ' abcdef ', 'abcdefg!', 'ABCDEFG!', 'Abcdefg1', 'Abcdefg '])(
  'rejects %s when a required character type is missing',
  (password) => {
    expect(newPasswordError(password)).toBeTruthy();
  },
);

it('rejects a blank password within the length range', () => {
  expect(newPasswordError(' '.repeat(8))).toBeTruthy();
});

it.each(['Abcdefg!', ' École$ ', 'Password@123'])('accepts %s with or without digits', (password) => {
  expect(newPasswordError(password)).toBe('');
});
