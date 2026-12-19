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

import { useCallback, useEffect, useMemo, useState } from 'react';
import { Dices, ExternalLink, MapPin, Play, Sparkles, X } from 'lucide-react';
import { api } from '../api';
import { MEDIA_LABELS, STATUS_LABELS, type LibraryEntry, type MediaType } from '../types';
import { MediaCover } from './MediaCover';

interface SurpriseModalProps {
  library: LibraryEntry[];
  onClose: () => void;
  onOpenDetail: (entry: LibraryEntry) => void;
  onStarted: (message: string) => void;
  onError: (message: string) => void;
}

type MoodPool = 'TO_READ' | 'FAVORITES' | 'ALL';
const MEDIA_TYPES: MediaType[] = ['BOOK', 'BD', 'COMICS', 'CD', 'VINYL'];

export function SurpriseModal({
  library,
  onClose,
  onOpenDetail,
  onStarted,
  onError,
}: SurpriseModalProps) {
  const [pool, setPool] = useState<MoodPool>(() =>
    library.some((e) => e.userMedia.status === 'TO_READ') ? 'TO_READ' : 'ALL'
  );
  const [typeFilter, setTypeFilter] = useState<MediaType | 'ALL'>('ALL');
  const [pick, setPick] = useState<LibraryEntry | null>(null);
  const [busy, setBusy] = useState(false);

  const candidates = useMemo(() => {
    return library.filter(({ media, userMedia }) => {
      if (typeFilter !== 'ALL' && media.type !== typeFilter) return false;
      if (pool === 'TO_READ') return userMedia.status === 'TO_READ';
      if (pool === 'FAVORITES') return (userMedia.rating ?? 0) >= 4;
      return true;
    });
  }, [library, pool, typeFilter]);

  const roll = useCallback(
    (avoidId?: string) => {
      if (candidates.length === 0) {
        setPick(null);
        return;
      }
      const list =
        candidates.length > 1 && avoidId
          ? candidates.filter((e) => e.userMedia.id !== avoidId)
          : candidates;
      const chosen = list[Math.floor(Math.random() * list.length)];
      setPick(chosen);
    },
    [candidates]
  );

  useEffect(() => {
    roll();
  }, [roll]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  const handleStartNow = async () => {
    if (!pick) return;
    setBusy(true);
    try {
      await api.updateLibraryEntry(pick.userMedia.id, {
        status: 'READING',
        rating: pick.userMedia.rating && pick.userMedia.rating > 0 ? pick.userMedia.rating : null,
        review: pick.userMedia.review,
        location: pick.userMedia.location ?? null,
        loanedTo: pick.userMedia.loanedTo ?? null,
        loanedAt: pick.userMedia.loanedAt ?? null,
      });
      onStarted(`« ${pick.media.title} » passé en cours !`);
      onClose();
    } catch (err) {
      onError(err instanceof Error ? err.message : 'Erreur lors de la mise à jour');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <div className="row" style={{ justifyContent: 'space-between', marginBottom: 14 }}>
          <div className="row" style={{ gap: 8 }}>
            <Sparkles size={18} color="var(--accent-hover)" />
            <h2 style={{ margin: 0, fontSize: '1.1rem' }}>Ce soir, je découvre…</h2>
          </div>
          <button
            type="button"
            className="btn"
            style={{ padding: '7px 9px' }}
            onClick={onClose}
            aria-label="Fermer"
          >
            <X size={16} />
          </button>
        </div>

        <div className="chips" style={{ marginBottom: 10 }}>
          {(
            [
              ['TO_READ', 'À découvrir'],
              ['FAVORITES', 'Favoris 4–5★'],
              ['ALL', 'Toute ma biblio'],
            ] as const
          ).map(([id, label]) => (
            <button
              key={id}
              type="button"
              className={`chip ${pool === id ? 'active' : ''}`}
              onClick={() => setPool(id)}
            >
              {label}
            </button>
          ))}
        </div>

        <div className="chips" style={{ marginBottom: 16 }}>
          <button
            type="button"
            className={`chip ${typeFilter === 'ALL' ? 'active' : ''}`}
            onClick={() => setTypeFilter('ALL')}
          >
            Tous formats
          </button>
          {MEDIA_TYPES.map((t) => (
            <button
              key={t}
              type="button"
              className={`chip ${typeFilter === t ? 'active' : ''}`}
              onClick={() => setTypeFilter(t)}
            >
              {MEDIA_LABELS[t]}
            </button>
          ))}
        </div>

        {!pick ? (
          <div className="empty" style={{ padding: '32px 16px' }}>
            Aucun titre dans ta bibliothèque ne correspond à ce filtre. Essaie « Toute ma biblio » !
          </div>
        ) : (
          <div className="surprise-stage">
            <div className="preview" style={{ marginTop: 0, paddingTop: 0, borderTop: 'none' }}>
              <div
                className="preview-cover"
                style={{
                  aspectRatio:
                    pick.media.type === 'CD' || pick.media.type === 'VINYL' ? '1 / 1' : '3 / 4',
                }}
              >
                <MediaCover
                  coverUrl={pick.media.coverUrl}
                  title={pick.media.title}
                  type={pick.media.type}
                />
              </div>
              <div className="preview-info">
                <div className="row" style={{ gap: 6, marginBottom: 6 }}>
                  <span className="chip active" style={{ padding: '2px 9px', fontSize: '0.72rem' }}>
                    {MEDIA_LABELS[pick.media.type] ?? pick.media.type}
                  </span>
                  <span className="chip" style={{ padding: '2px 9px', fontSize: '0.72rem' }}>
                    {STATUS_LABELS[pick.userMedia.status]}
                  </span>
                </div>
                <h3 style={{ margin: '0 0 4px', fontSize: '1.15rem' }}>{pick.media.title}</h3>
                <p className="card-sub" style={{ margin: '0 0 6px', whiteSpace: 'normal' }}>
                  {pick.media.author}
                  {pick.media.publicationYear ? ` · ${pick.media.publicationYear}` : ''}
                </p>
                {pick.userMedia.location && (
                  <div className="card-location" style={{ marginBottom: 8 }}>
                    <MapPin size={12} />
                    <span>{pick.userMedia.location}</span>
                  </div>
                )}
                {pick.media.tags && (
                  <div className="tag-list">
                    {pick.media.tags
                      .split(',')
                      .map((t) => t.trim())
                      .filter(Boolean)
                      .slice(0, 4)
                      .map((tag) => (
                        <span key={tag} className="tag-pill">
                          {tag}
                        </span>
                      ))}
                  </div>
                )}
              </div>
            </div>

            {pick.media.summary && (
              <div className="summary-box" style={{ marginTop: 12 }}>
                <p style={{ WebkitLineClamp: 4, display: '-webkit-box', WebkitBoxOrient: 'vertical', overflow: 'hidden' }}>
                  {pick.media.summary}
                </p>
              </div>
            )}

            <div className="row" style={{ marginTop: 16, gap: 8 }}>
              <button
                type="button"
                className="btn btn-sky"
                disabled={candidates.length <= 1}
                onClick={() => roll(pick.userMedia.id)}
              >
                <Dices size={16} />
                Autre tirage ({candidates.length})
              </button>
              {pick.userMedia.status !== 'READING' && (
                <button
                  type="button"
                  className="btn btn-primary"
                  style={{ flex: 1 }}
                  disabled={busy}
                  onClick={handleStartNow}
                >
                  <Play size={15} />
                  C’est parti (En cours)
                </button>
              )}
              <button
                type="button"
                className="btn"
                onClick={() => {
                  onClose();
                  onOpenDetail(pick);
                }}
              >
                <ExternalLink size={15} />
                Fiche
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
