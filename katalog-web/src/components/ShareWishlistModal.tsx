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

import { useEffect, useState } from 'react';
import { Check, Copy, ExternalLink, Gift, ShieldCheck, Trash2, X } from 'lucide-react';
import { api } from '../api';
import type { ShareLink } from '../types';

interface ShareWishlistModalProps {
  defaultName?: string | null;
  onClose: () => void;
  onNotify: (msg: string, isError?: boolean) => void;
}

export function ShareWishlistModal({ defaultName, onClose, onNotify }: ShareWishlistModalProps) {
  const [share, setShare] = useState<ShareLink | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [displayName, setDisplayName] = useState(
    defaultName ? `Wishlist de ${defaultName}` : 'Ma Wishlist Katalog'
  );
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    (async () => {
      try {
        const existing = await api.getWishlistShare();
        setShare(existing);
      } catch (err) {
        onNotify(err instanceof Error ? err.message : 'Erreur', true);
      } finally {
        setLoading(false);
      }
    })();
  }, [onNotify]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  const shareUrl = share ? `${window.location.origin}/share/${share.token}` : '';

  const handleCreate = async () => {
    setBusy(true);
    try {
      const created = await api.createWishlistShare(displayName);
      setShare(created);
      onNotify('Lien de partage anti-spoiler activé !');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Erreur', true);
    } finally {
      setBusy(false);
    }
  };

  const handleRevoke = async () => {
    setBusy(true);
    try {
      await api.revokeWishlistShare();
      setShare(null);
      onNotify('Lien de partage révoqué');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Erreur', true);
    } finally {
      setBusy(false);
    }
  };

  const handleCopy = async () => {
    if (!shareUrl) return;
    try {
      await navigator.clipboard.writeText(shareUrl);
      setCopied(true);
      onNotify('Lien copié dans le presse-papiers');
      window.setTimeout(() => setCopied(false), 2000);
    } catch {
      onNotify('Copie impossible — sélectionne le lien manuellement', true);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <div className="row" style={{ justifyContent: 'space-between', marginBottom: 14 }}>
          <div className="row" style={{ gap: 8 }}>
            <Gift size={18} color="var(--accent-hover)" />
            <h2 style={{ margin: 0, fontSize: '1.1rem' }}>Partager ma Wishlist (Anti-Spoiler)</h2>
          </div>
          <button type="button" className="btn" style={{ padding: '7px 9px' }} onClick={onClose} aria-label="Fermer">
            <X size={16} />
          </button>
        </div>

        <div className="summary-box" style={{ marginTop: 0, marginBottom: 16 }}>
          <div className="row" style={{ gap: 8, marginBottom: 4 }}>
            <ShieldCheck size={15} color="var(--success)" />
            <strong style={{ fontSize: '0.86rem' }}>Garantie Anti-Spoiler</strong>
          </div>
          <p>
            Tes proches peuvent consulter ta wishlist sans compte et cocher discrètement « Je m’en occupe » pour éviter les doublons. Toi, tu ne vois jamais ce qui a été réservé !
          </p>
        </div>

        {loading ? (
          <div className="empty" style={{ padding: 20 }}>Chargement…</div>
        ) : share ? (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            <div className="field">
              <label>Lien public de partage</label>
              <div className="row" style={{ gap: 8 }}>
                <input className="input" style={{ flex: 1 }} readOnly value={shareUrl} />
                <button type="button" className="btn btn-primary" onClick={handleCopy}>
                  {copied ? <Check size={15} /> : <Copy size={15} />}
                  {copied ? 'Copié' : 'Copier'}
                </button>
              </div>
            </div>
            <div className="row" style={{ justifyContent: 'space-between', marginTop: 6 }}>
              <a className="btn btn-sky" href={shareUrl} target="_blank" rel="noreferrer" style={{ textDecoration: 'none' }}>
                <ExternalLink size={15} />
                Aperçu invités
              </a>
              <button type="button" className="btn btn-danger" disabled={busy} onClick={handleRevoke}>
                <Trash2 size={15} />
                Révoquer le lien
              </button>
            </div>
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            <div className="field">
              <label>Titre affiché à tes proches</label>
              <input
                className="input"
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                placeholder="Ex. Wishlist de Noël de Loris"
              />
            </div>
            <button type="button" className="btn btn-primary" disabled={busy} onClick={handleCreate}>
              <Gift size={16} />
              Créer un lien de partage
            </button>
          </div>
        )}
      </div>
    </div>
  );
}
