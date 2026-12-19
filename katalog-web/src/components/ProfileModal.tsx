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

import { useCallback, useEffect, useState } from 'react';
import { Database, ExternalLink, Fingerprint, LogIn, LogOut, Plus, ShieldCheck, Trash2, User, X } from 'lucide-react';
import { api } from '../api';
import { deletePasskey, listPasskeys, type AuthConfig, type PasskeyCredential } from '../auth';
import { MEDIA_LABELS, type MediaType, type SourceInfo } from '../types';

export interface UserPreferences {
  defaultScannerType: MediaType | '';
  compactGrid: boolean;
  showSourceBadge: boolean;
}

export const DEFAULT_PREFERENCES: UserPreferences = {
  defaultScannerType: '',
  compactGrid: false,
  showSourceBadge: true,
};

const PREFS_KEY = 'katalog_preferences';

export function loadPreferences(): UserPreferences {
  try {
    const raw = localStorage.getItem(PREFS_KEY);
    if (!raw) return DEFAULT_PREFERENCES;
    return { ...DEFAULT_PREFERENCES, ...(JSON.parse(raw) as Partial<UserPreferences>) };
  } catch {
    return DEFAULT_PREFERENCES;
  }
}

export function savePreferences(prefs: UserPreferences): void {
  localStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
}

interface ProfileModalProps {
  username: string | null;
  authConfig: AuthConfig | null;
  isAuthenticated: boolean;
  preferences: UserPreferences;
  onChangePreferences: (next: UserPreferences) => void;
  onSetupPasskey: () => void;
  onNotify: (msg: string, isError?: boolean) => void;
  onLogin: () => void;
  onLogout: () => void;
  onClose: () => void;
}

const TYPES: MediaType[] = ['BOOK', 'BD', 'COMICS', 'CD', 'VINYL'];

export function ProfileModal({
  username,
  authConfig,
  isAuthenticated,
  preferences,
  onChangePreferences,
  onSetupPasskey,
  onNotify,
  onLogin,
  onLogout,
  onClose,
}: ProfileModalProps) {
  const [passkeyStatus, setPasskeyStatus] = useState<'loading' | 'loaded' | 'unavailable'>('loading');
  const [passkeys, setPasskeys] = useState<PasskeyCredential[]>([]);
  const [sources, setSources] = useState<SourceInfo[]>([]);
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);

  const isKeycloak = Boolean(authConfig?.issuer?.includes('/realms/'));

  const loadPasskeys = useCallback(async () => {
    if (!authConfig?.enabled || !isAuthenticated || !isKeycloak) {
      setPasskeyStatus('unavailable');
      return;
    }
    setPasskeyStatus('loading');
    const items = await listPasskeys(authConfig);
    if (items === null) {
      setPasskeyStatus('unavailable');
      return;
    }
    setPasskeys(items);
    setPasskeyStatus('loaded');
  }, [authConfig, isAuthenticated, isKeycloak]);

  useEffect(() => {
    loadPasskeys();
  }, [loadPasskeys]);

  useEffect(() => {
    api.getSources().then(setSources).catch(() => {});
  }, []);

  const handleDeletePasskey = async (cred: PasskeyCredential) => {
    if (!authConfig) return;
    if (confirmDeleteId !== cred.id) {
      setConfirmDeleteId(cred.id);
      return;
    }
    setDeletingId(cred.id);
    try {
      await deletePasskey(authConfig, cred.id);
      setConfirmDeleteId(null);
      onNotify(`Clé « ${cred.userLabel} » supprimée`);
      await loadPasskeys();
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Erreur lors de la suppression', true);
    } finally {
      setDeletingId(null);
    }
  };

  const accountUrl =
    authConfig?.enabled && authConfig.issuer
      ? isKeycloak
        ? `${authConfig.issuer.replace(/\/$/, '')}/account`
        : `${authConfig.issuer.replace(/\/$/, '')}/settings/account`
      : null;

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal" style={{ maxWidth: 460 }} onClick={(e) => e.stopPropagation()}>
        <div className="row" style={{ justifyContent: 'space-between', marginBottom: 16 }}>
          <div className="row">
            <div
              style={{
                width: 40,
                height: 40,
                borderRadius: '50%',
                background: 'var(--accent)',
                color: '#111',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                fontWeight: 700,
                fontSize: '1.05rem',
              }}
            >
              {username ? username.charAt(0).toUpperCase() : <User size={20} />}
            </div>
            <div>
              <div style={{ fontWeight: 600 }}>{username ?? 'Utilisateur local'}</div>
              <div className="card-sub">
                {authConfig?.enabled
                  ? isAuthenticated
                    ? 'Connecté via SSO (OIDC)'
                    : 'Non connecté'
                  : 'Mode local (SSO désactivé)'}
              </div>
            </div>
          </div>

          {sources.length > 0 && (
            <div className="panel" style={{ marginBottom: 0, padding: 14 }}>
              <h2 style={{ fontSize: '0.95rem', marginBottom: 10, display: 'flex', alignItems: 'center', gap: 6 }}>
                <Database size={15} color="var(--accent-sky)" />
                Sources de données actives ({sources.length})
              </h2>
              <div className="chips">
                {sources.map((src) => (
                  <span
                    key={src.id}
                    className={`chip ${src.custom ? 'active' : ''}`}
                    style={{ cursor: 'default', fontSize: '0.76rem', padding: '4px 10px' }}
                    title={`${src.kind} · ${src.supportsLookup ? 'Scan' : ''}${src.supportsLookup && src.supportsSearch ? ' + ' : ''}${src.supportsSearch ? 'Recherche' : ''}`}
                  >
                    {src.name}
                    {src.custom ? ' ★' : ''}
                  </span>
                ))}
              </div>
            </div>
          )}
          <button className="btn" onClick={onClose} aria-label="Fermer">
            <X size={16} />
          </button>
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          <div className="panel" style={{ marginBottom: 0, padding: 14 }}>
            <h2 style={{ fontSize: '0.95rem', marginBottom: 12 }}>Préférences</h2>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
              <div className="field">
                <label>Type par défaut dans le scanner</label>
                <select
                  className="select"
                  value={preferences.defaultScannerType}
                  onChange={(e) =>
                    onChangePreferences({
                      ...preferences,
                      defaultScannerType: e.target.value as MediaType | '',
                    })
                  }
                >
                  <option value="">Automatique (ISBN / EAN)</option>
                  {TYPES.map((t) => (
                    <option key={t} value={t}>
                      {MEDIA_LABELS[t]}
                    </option>
                  ))}
                </select>
              </div>

              <label className="row" style={{ cursor: 'pointer', fontSize: '0.88rem' }}>
                <input
                  type="checkbox"
                  checked={preferences.compactGrid}
                  onChange={(e) =>
                    onChangePreferences({ ...preferences, compactGrid: e.target.checked })
                  }
                />
                Grille compacte (plus de cartes par ligne)
              </label>

              <label className="row" style={{ cursor: 'pointer', fontSize: '0.88rem' }}>
                <input
                  type="checkbox"
                  checked={preferences.showSourceBadge}
                  onChange={(e) =>
                    onChangePreferences({ ...preferences, showSourceBadge: e.target.checked })
                  }
                />
                Afficher la source d’enrichissement (BnF, MusicBrainz…)
              </label>
            </div>
          </div>

          {sources.length > 0 && (
            <div className="panel" style={{ marginBottom: 0, padding: 14 }}>
              <h2 style={{ fontSize: '0.95rem', marginBottom: 10, display: 'flex', alignItems: 'center', gap: 6 }}>
                <Database size={15} color="var(--accent-sky)" />
                Sources de données actives ({sources.length})
              </h2>
              <div className="chips">
                {sources.map((src) => (
                  <span
                    key={src.id}
                    className={`chip ${src.custom ? 'active' : ''}`}
                    style={{ cursor: 'default', fontSize: '0.76rem', padding: '4px 10px' }}
                    title={`${src.kind} · ${src.supportsLookup ? 'Scan' : ''}${src.supportsLookup && src.supportsSearch ? ' + ' : ''}${src.supportsSearch ? 'Recherche' : ''}`}
                  >
                    {src.name}
                    {src.custom ? ' ★' : ''}
                  </span>
                ))}
              </div>
            </div>
          )}

          {authConfig?.enabled && isAuthenticated && isKeycloak && (
            <div className="panel" style={{ marginBottom: 0, padding: 14 }}>
              <h2 style={{ fontSize: '0.95rem', marginBottom: 10 }}>Biométrie (Passkey)</h2>
              {passkeyStatus === 'loading' && (
                <div className="card-sub">Vérification…</div>
              )}
              {passkeyStatus === 'loaded' && passkeys.length === 0 && (
                <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                  <div className="card-sub" style={{ whiteSpace: 'normal' }}>
                    Active la biométrie (empreinte, Face ID) pour te connecter en un geste sans mot de passe.
                  </div>
                  <button className="btn btn-primary" style={{ width: '100%' }} onClick={onSetupPasskey}>
                    <Fingerprint size={16} />
                    Activer la biométrie (Passkey)
                  </button>
                </div>
              )}
              {passkeyStatus === 'loaded' && passkeys.length > 0 && (
                <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                  {passkeys.map((cred) => (
                    <div
                      key={cred.id}
                      className="row"
                      style={{
                        justifyContent: 'space-between',
                        padding: '8px 10px',
                        borderRadius: 10,
                        background: 'var(--bg)',
                        border: '1px solid var(--border)',
                      }}
                    >
                      <div className="row" style={{ gap: 8, minWidth: 0 }}>
                        <Fingerprint size={16} color="var(--accent)" />
                        <div style={{ minWidth: 0 }}>
                          <div style={{ fontSize: '0.88rem', fontWeight: 600, overflow: 'hidden', textOverflow: 'ellipsis' }}>
                            {cred.userLabel}
                          </div>
                          {cred.createdDate && (
                            <div className="card-sub" style={{ fontSize: '0.75rem' }}>
                              Ajoutée le {new Date(cred.createdDate).toLocaleDateString('fr-FR')}
                            </div>
                          )}
                        </div>
                      </div>
                      <button
                        className={`btn ${confirmDeleteId === cred.id ? 'btn-danger' : ''}`}
                        style={{ padding: '6px 10px', fontSize: '0.8rem', flexShrink: 0 }}
                        disabled={deletingId === cred.id}
                        onClick={() => handleDeletePasskey(cred)}
                        title="Supprimer cette clé d’accès"
                      >
                        <Trash2 size={14} />
                        {deletingId === cred.id
                          ? 'Suppression…'
                          : confirmDeleteId === cred.id
                            ? 'Confirmer'
                            : 'Supprimer'}
                      </button>
                    </div>
                  ))}
                  <button
                    className="btn"
                    style={{ width: '100%', marginTop: 4, fontSize: '0.85rem' }}
                    onClick={onSetupPasskey}
                  >
                    <Plus size={15} />
                    Ajouter un autre appareil
                  </button>
                </div>
              )}
              {passkeyStatus === 'unavailable' && (
                <button className="btn" style={{ width: '100%' }} onClick={onSetupPasskey}>
                  <Fingerprint size={16} />
                  Configurer la biométrie (Passkey)
                </button>
              )}
            </div>
          )}

          {accountUrl && (
            <a
              href={accountUrl}
              target="_blank"
              rel="noreferrer"
              className="btn"
              style={{ textDecoration: 'none', justifyContent: 'space-between' }}
            >
              <span className="row" style={{ gap: 8 }}>
                <ShieldCheck size={16} />
                {isKeycloak ? 'Gérer mon compte & sécurité' : 'Gérer mon compte & mes Passkeys'}
              </span>
              <ExternalLink size={15} />
            </a>
          )}

          {authConfig?.enabled && (
            <div className="row" style={{ justifyContent: 'flex-end' }}>
              {isAuthenticated ? (
                <button className="btn btn-danger" style={{ width: '100%' }} onClick={onLogout}>
                  <LogOut size={16} />
                  Se déconnecter
                </button>
              ) : (
                <button className="btn btn-primary" style={{ width: '100%' }} onClick={onLogin}>
                  <LogIn size={16} />
                  Se connecter avec le SSO
                </button>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
