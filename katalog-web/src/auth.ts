/*
 * Copyright 2026 FuzzyForge
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

export interface AuthConfig {
  enabled: boolean;
  issuer: string;
  clientId: string;
}

export interface PasskeyCredential {
  id: string;
  userLabel: string;
  createdDate?: number;
}

interface OidcDiscovery {
  authorization_endpoint: string;
  token_endpoint: string;
  end_session_endpoint?: string;
}

const TOKEN_KEY = 'katalog_access_token';
const ID_TOKEN_KEY = 'katalog_id_token';
const VERIFIER_KEY = 'katalog_pkce_verifier';
const STATE_KEY = 'katalog_pkce_state';

function base64UrlEncode(bytes: Uint8Array): string {
  let binary = '';
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function randomString(length = 43): string {
  const bytes = new Uint8Array(length);
  crypto.getRandomValues(bytes);
  return base64UrlEncode(bytes);
}

async function sha256Base64Url(input: string): Promise<string> {
  const data = new TextEncoder().encode(input);
  const hash = await crypto.subtle.digest('SHA-256', data);
  return base64UrlEncode(new Uint8Array(hash));
}

async function discover(issuer: string): Promise<OidcDiscovery> {
  const base = issuer.replace(/\/$/, '');
  const res = await fetch(`${base}/.well-known/openid-configuration`);
  if (!res.ok) throw new Error(`OIDC discovery failed (${res.status})`);
  return (await res.json()) as OidcDiscovery;
}

export function getAccessToken(): string | null {
  return sessionStorage.getItem(TOKEN_KEY);
}

function decodeJwtPayload<T>(token: string): T | null {
  try {
    const part = token.split('.')[1];
    if (!part) return null;
    const base64 = part.replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64 + '='.repeat((4 - (base64.length % 4)) % 4);
    const bytes = Uint8Array.from(atob(padded), (c) => c.charCodeAt(0));
    const json = new TextDecoder().decode(bytes);
    return JSON.parse(json) as T;
  } catch {
    return null;
  }
}

export function getUsernameFromToken(token: string | null): string | null {
  const idToken = sessionStorage.getItem(ID_TOKEN_KEY);
  const candidates = [idToken, token].filter((t): t is string => Boolean(t));
  type UserClaims = {
    preferred_username?: string;
    name?: string;
    given_name?: string;
    email?: string;
    sub?: string;
  };
  let fallbackSub: string | null = null;
  for (const t of candidates) {
    const claims = decodeJwtPayload<UserClaims>(t);
    if (!claims) continue;
    const human = claims.preferred_username || claims.name || claims.given_name || claims.email;
    if (human && human.trim()) return human.trim();
    if (!fallbackSub && claims.sub) fallbackSub = claims.sub;
  }
  return fallbackSub;
}

export async function fetchAuthConfig(): Promise<AuthConfig> {
  const res = await fetch('/api/auth/config');
  if (!res.ok) return { enabled: false, issuer: '', clientId: '' };
  return (await res.json()) as AuthConfig;
}

export async function startLogin(config: AuthConfig, extraParams?: Record<string, string>): Promise<void> {
  const discovery = await discover(config.issuer);
  const verifier = randomString(64);
  const challenge = await sha256Base64Url(verifier);
  const state = randomString(24);
  sessionStorage.setItem(VERIFIER_KEY, verifier);
  sessionStorage.setItem(STATE_KEY, state);

  const redirectUri = `${window.location.origin}/`;
  const params = new URLSearchParams({
    client_id: config.clientId,
    response_type: 'code',
    scope: 'openid profile email',
    redirect_uri: redirectUri,
    code_challenge: challenge,
    code_challenge_method: 'S256',
    state,
    ...extraParams,
  });
  window.location.assign(`${discovery.authorization_endpoint}?${params.toString()}`);
}

export async function startPasskeySetup(config: AuthConfig): Promise<void> {
  await startLogin(config, { kc_action: 'webauthn-register-passwordless' });
}

interface AccountCredentialContainer {
  type?: string;
  userCredentialMetadatas?: Array<{
    credential?: {
      id?: string;
      userLabel?: string;
      createdDate?: number;
    };
  }>;
}

export async function listPasskeys(config: AuthConfig): Promise<PasskeyCredential[] | null> {
  const token = getAccessToken();
  if (!token || !config.issuer) return null;
  const base = config.issuer.replace(/\/$/, '');
  try {
    const res = await fetch(`${base}/account/credentials?type=webauthn-passwordless`, {
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: 'application/json',
      },
    });
    if (!res.ok) return null;
    const containers = (await res.json()) as AccountCredentialContainer[];
    const result: PasskeyCredential[] = [];
    for (const container of containers) {
      for (const meta of container.userCredentialMetadatas ?? []) {
        const cred = meta.credential;
        if (cred?.id) {
          result.push({
            id: cred.id,
            userLabel: cred.userLabel?.trim() || 'Clé d’accès',
            createdDate: cred.createdDate,
          });
        }
      }
    }
    return result;
  } catch {
    return null;
  }
}

export async function deletePasskey(config: AuthConfig, credentialId: string): Promise<void> {
  const token = getAccessToken();
  if (!token || !config.issuer) throw new Error('Session expirée');
  const base = config.issuer.replace(/\/$/, '');
  const res = await fetch(`${base}/account/credentials/${encodeURIComponent(credentialId)}`, {
    method: 'DELETE',
    headers: {
      Authorization: `Bearer ${token}`,
      Accept: 'application/json',
    },
  });
  if (!res.ok) {
    throw new Error(`Impossible de supprimer la clé d’accès (HTTP ${res.status})`);
  }
}

export async function handleCallbackIfPresent(config: AuthConfig): Promise<boolean> {
  const url = new URL(window.location.href);
  const code = url.searchParams.get('code');
  const state = url.searchParams.get('state');
  if (!code) return false;

  const expectedState = sessionStorage.getItem(STATE_KEY);
  const verifier = sessionStorage.getItem(VERIFIER_KEY);
  sessionStorage.removeItem(STATE_KEY);
  sessionStorage.removeItem(VERIFIER_KEY);

  // Nettoyer l'URL
  window.history.replaceState({}, document.title, '/');

  if (!verifier || (expectedState && state !== expectedState)) {
    throw new Error('État OIDC invalide');
  }

  const discovery = await discover(config.issuer);
  const body = new URLSearchParams({
    grant_type: 'authorization_code',
    client_id: config.clientId,
    code,
    redirect_uri: `${window.location.origin}/`,
    code_verifier: verifier,
  });
  const res = await fetch(discovery.token_endpoint, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body,
  });
  if (!res.ok) throw new Error(`Échange de code OIDC échoué (${res.status})`);
  const tokens = (await res.json()) as { access_token?: string; id_token?: string };
  if (tokens.access_token) sessionStorage.setItem(TOKEN_KEY, tokens.access_token);
  if (tokens.id_token) sessionStorage.setItem(ID_TOKEN_KEY, tokens.id_token);
  return true;
}

export function clearSession(): void {
  sessionStorage.removeItem(TOKEN_KEY);
  sessionStorage.removeItem(ID_TOKEN_KEY);
}

function isTokenUnexpired(token: string | null): boolean {
  if (!token) return false;
  const claims = decodeJwtPayload<{ exp?: number }>(token);
  return typeof claims?.exp === 'number' && claims.exp * 1000 > Date.now();
}

export async function logout(config: AuthConfig): Promise<void> {
  const idToken = sessionStorage.getItem(ID_TOKEN_KEY);
  clearSession();
  try {
    const discovery = await discover(config.issuer);
    if (discovery.end_session_endpoint) {
      const params = new URLSearchParams({
        post_logout_redirect_uri: `${window.location.origin}/`,
        client_id: config.clientId,
      });
      if (idToken && isTokenUnexpired(idToken)) {
        params.set('id_token_hint', idToken);
      }
      window.location.assign(`${discovery.end_session_endpoint}?${params.toString()}`);
      return;
    }
  } catch {
    // fallback local reload
  }
  window.location.reload();
}
