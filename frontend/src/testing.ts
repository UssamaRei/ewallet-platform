/** Lets pending promises (such as the token lookup in the interceptor) settle. */
export const flushPromises = () => new Promise<void>((resolve) => setTimeout(resolve));
