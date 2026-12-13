import { HttpErrorResponse } from '@angular/common/http';

interface ProblemDetail {
  detail?: string;
  errors?: Record<string, string>;
}

/** A message for the user, taken from the services' RFC 7807 problem responses when there is one. */
export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return 'The server cannot be reached. Please try again in a moment.';
    }
    const problem = error.error as ProblemDetail | null;
    if (problem?.errors) {
      return Object.entries(problem.errors)
        .map(([field, message]) => `${field}: ${message}`)
        .join(', ');
    }
    if (problem?.detail) {
      return problem.detail;
    }
    if (error.status === 403) {
      return 'You are not allowed to do this.';
    }
  }
  return 'Something went wrong. Please try again.';
}
