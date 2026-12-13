/** Where the gateway and Keycloak live. Local development values. */
export const environment = {
  apiUrl: 'http://localhost:8080',
  keycloak: {
    url: 'http://localhost:8180',
    realm: 'ewallet',
    clientId: 'ewallet-web',
  },
};
