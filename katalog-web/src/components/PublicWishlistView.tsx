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
import { Check, Gift, Lock, RotateCcw } from 'lucide-react';
import { api } from '../api';
import { MEDIA_LABELS, type PublicWishlistResponse } from '../types';
import { MediaCover } from './MediaCover';

interface PublicWishlistViewProps {
  token: string;
}

export function PublicWishlistView({ token }: PublicWishlistViewProps) {
  const [data, setData] = useState<PublicWishlistResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [guestName, setGuestName] = useState('');
  const [busyId, setBusyId] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);

  const notify = (msg: string) => {
    setToast(msg);
    window.setTimeout(() => setToast(null), 3500);
  };

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await api.getPublicWishlist(token);
      setData(res);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Lien introuvable');
    } finally {
      setLoading(false);
    }
  }, [token]);

  useEffect(() => {
    load();
  }, [load]);

  const handleReserve = async (wishlistId: string, title: string) => {
    setBusyId(wishlistId);
    try {
      await api.reservePublicWishlistItem(token, wishlistId, guestName);
      notify(`« ${title} » réservé ! (Secret gardé pour le propriétaire)`);
      await load();
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Erreur lors de la réservation');
    } finally {
      setBusyId(null);
    }
  };

  const handleUnreserve = async (wishlistId: string, title: string) => {
    setBusyId(wishlistId);
    try {
      await api.unreservePublicWishlistItem(token, wishlistId);
      notify(`Réservation libérée pour « ${title} »`);
      await load();
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Erreur');
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="app">
      {toast && <div className="toast">{toast}</div>}

      <header className="header">
        <div className="brand">
          <img src="/icon.svg" alt="Katalog" width={36} height={36} />
          <div>
            <h1>{data?.displayName || 'Wishlist Katalog'}</h1>
            <span>Liste d’envies partagée · Mode Anti-Spoiler</span>
          </div>
        </div>
        <span className="chip active">
          <Gift size={13} style={{ marginRight: 5, verticalAlign: '-2px' }} />
          Accès invités
        </span>
      </header>

      <div className="panel discover-welcome" style={{ marginBottom: 20 }}>
        <div className="discover-welcome-head">
          <Lock size={16} color="var(--accent-sky)" />
          <span>Réservez un cadeau sans gâcher la surprise</span>
        </div>
        <p className="card-sub" style={{ whiteSpace: 'normal', margin: '0 0 12px' }}>
          Lorsque vous réservez un titre, les autres proches voient qu’il est déjà pris (zéro doublon), mais le propriétaire de la liste ne voit jamais ce qui est réservé.
        </p>
        <div className="row" style={{ gap: 10 }}>
          <input
            className="input"
            style={{ maxWidth: 280, flex: 1 }}
            placeholder="Votre prénom (optionnel, ex. Maman)"
            value={guestName}
            onChange={(e) => setGuestName(e.target.value)}
          />
        </div>
      </div>

      {loading ? (
        <div className="empty">Chargement de la liste d’envies…</div>
      ) : error ? (
        <div className="empty">
          <p>{error}</p>
        </div>
      ) : !data || data.items.length === 0 ? (
        <div className="empty">Cette liste d’envies est vide pour le moment.</div>
      ) : (
        <div className="search-grid">
          {data.items.map(({ wishlistId, media, reserved, reservedBy }) => {
            const isMusic = media.type === 'CD' || media.type === 'VINYL';
            return (
              <article key={wishlistId} className="search-card" style={{ cursor: 'default' }}>
                <div className={`search-card-cover ${isMusic ? 'square' : ''}`}>
                  <MediaCover coverUrl={media.coverUrl} title={media.title} type={media.type} showFallbackTitle />
                  <span className="badge-type" data-type={media.type}>
                    {MEDIA_LABELS[media.type] ?? media.type}
                  </span>
                </div>
                <div className="search-card-body">
                  <div className="search-card-title">{media.title}</div>
                  <div className="search-card-author">{media.author}</div>
                  {(media.publisher || media.publicationYear > 0) && (
                    <div className="search-card-meta">
                      {[media.publisher, media.publicationYear || null].filter(Boolean).join(' · ')}
                    </div>
                  )}
                  {media.summary && <p className="search-card-summary">{media.summary}</p>}

                  <div className="search-card-actions">
                    {reserved ? (
                      <>
                        <span className="btn btn-added" style={{ flex: 1, cursor: 'default' }}>
                          <Check size={14} />
                          Réservé{reservedBy ? ` (${reservedBy})` : ''}
                        </span>
                        <button
                          type="button"
                          className="btn"
                          disabled={busyId !== null}
                          onClick={() => handleUnreserve(wishlistId, media.title)}
                          title="Libérer la réservation"
                          aria-label="Libérer la réservation"
                        >
                          <RotateCcw size={14} />
                        </button>
                      </>
                    ) : (
                      <button
                        type="button"
                        className="btn btn-primary"
                        disabled={busyId !== null}
                        onClick={() => handleReserve(wishlistId, media.title)}
                      >
                        <Gift size={15} />
                        Je m’en occupe
                      </button>
                    )}
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </div>
  );
}
