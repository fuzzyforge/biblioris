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

import { useEffect, useMemo, useState } from 'react';
import { BookOpen, Disc3, FolderHeart, HandHeart, MapPin, RotateCcw, Star, Trash2, X } from 'lucide-react';
import { api } from '../api';
import {
  MEDIA_LABELS,
  SOURCE_LABELS,
  STATUS_LABELS,
  type LibraryEntry,
  type MediaCollection,
  type ReadStatus,
} from '../types';
import { MediaCover } from './MediaCover';

interface DetailModalProps {
  entry: LibraryEntry;
  library?: LibraryEntry[];
  collections?: MediaCollection[];
  existingLocations?: string[];
  existingSeries?: string[];
  onClose: () => void;
  onSelectEntry?: (entry: LibraryEntry) => void;
  onToggleCollection?: (collectionId: string, bookId: string, currentlyIn: boolean) => Promise<void>;
  onUpdated: (message?: string) => void;
  onError: (msg: string) => void;
}

const STATUSES: ReadStatus[] = ['TO_READ', 'READING', 'READ'];

function daysSince(isoDate?: string | null): number | null {
  if (!isoDate) return null;
  const ms = Date.now() - new Date(isoDate).getTime();
  if (Number.isNaN(ms)) return null;
  return Math.max(0, Math.floor(ms / (1000 * 60 * 60 * 24)));
}

export function DetailModal({
  entry,
  library = [],
  collections = [],
  existingLocations = [],
  existingSeries = [],
  onClose,
  onSelectEntry,
  onToggleCollection,
  onUpdated,
  onError,
}: DetailModalProps) {
  const { media, userMedia } = entry;
  const [status, setStatus] = useState<ReadStatus>(userMedia.status);
  const [rating, setRating] = useState<number>(userMedia.rating ?? 0);
  const [review, setReview] = useState<string>(userMedia.review ?? '');
  const [location, setLocation] = useState<string>(userMedia.location ?? '');
  const [loanedTo, setLoanedTo] = useState<string>(userMedia.loanedTo ?? '');
  const [series, setSeries] = useState<string>(media.series ?? '');
  const [volume, setVolume] = useState<string>(media.volume ?? '');
  const [saving, setSaving] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const loanedDays = daysSince(userMedia.loanedAt);
  const isMusic = media.type === 'CD' || media.type === 'VINYL';

  // Accord Cross-Média : propose jusqu'à 3 disques sur un livre/BD/comics (et inversement)
  const crossMediaPairings = useMemo(() => {
    const opposite = library.filter((e) => {
      const mIsMusic = e.media.type === 'CD' || e.media.type === 'VINYL';
      return e.media.id !== media.id && mIsMusic !== isMusic;
    });
    if (opposite.length === 0) return [];
    const tokens = (raw?: string | null) =>
      new Set(
        (raw ?? '')
          .toLowerCase()
          .split(/[\s,;:/-]+/)
          .filter((w) => w.length >= 3)
      );
    const myTokens = new Set([...tokens(media.tags), ...tokens(media.summary), ...tokens(media.title)]);
    const myDecade = media.publicationYear > 0 ? Math.floor(media.publicationYear / 10) : 0;

    return opposite
      .map((candidate) => {
        let score = 0;
        const cTokens = new Set([
          ...tokens(candidate.media.tags),
          ...tokens(candidate.media.summary),
          ...tokens(candidate.media.title),
        ]);
        for (const t of myTokens) {
          if (cTokens.has(t)) score += 3;
        }
        const cDecade = candidate.media.publicationYear > 0 ? Math.floor(candidate.media.publicationYear / 10) : 0;
        if (myDecade > 0 && myDecade === cDecade) score += 2;
        if ((candidate.userMedia.rating ?? 0) >= 4) score += 1;
        return { candidate, score };
      })
      .sort((a, b) => b.score - a.score)
      .slice(0, 3)
      .map((x) => x.candidate);
  }, [library, media, isMusic]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  const handleSave = async () => {
    setSaving(true);
    try {
      await api.updateLibraryEntry(userMedia.id, {
        status,
        rating: rating > 0 ? rating : null,
        review: review.trim() || null,
        location: location.trim() || null,
        loanedTo: loanedTo.trim() || null,
        loanedAt:
          loanedTo.trim() && loanedTo.trim() === (userMedia.loanedTo ?? '')
            ? userMedia.loanedAt ?? null
            : null,
      });
      if (series.trim() !== (media.series ?? '') || volume.trim() !== (media.volume ?? '')) {
        await api.updateBookMetadata(media.id, {
          series: series.trim(),
          volume: volume.trim(),
        });
      }
      onUpdated('Fiche mise à jour');
      onClose();
    } catch (err) {
      onError(err instanceof Error ? err.message : 'Erreur lors de la sauvegarde');
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async () => {
    if (!confirmDelete) {
      setConfirmDelete(true);
      return;
    }
    setSaving(true);
    try {
      await api.removeFromLibrary(userMedia.id);
      onUpdated(`« ${media.title} » retiré de ta bibliothèque`);
      onClose();
    } catch (err) {
      onError(err instanceof Error ? err.message : 'Erreur lors de la suppression');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <div className="row" style={{ justifyContent: 'space-between', marginBottom: 14 }}>
          <div className="row">
            <span className="chip active">{MEDIA_LABELS[media.type] ?? media.type}</span>
            {media.source && (
              <span className="chip">{SOURCE_LABELS[media.source] ?? media.source}</span>
            )}
          </div>
          <button className="btn" style={{ padding: '7px 9px' }} onClick={onClose} aria-label="Fermer">
            <X size={16} />
          </button>
        </div>

        <div className="preview" style={{ marginTop: 0, paddingTop: 0, borderTop: 'none' }}>
          <div className="preview-cover" style={{ aspectRatio: isMusic ? '1 / 1' : '3 / 4' }}>
            <MediaCover coverUrl={media.coverUrl} title={media.title} type={media.type} />
          </div>
          <div className="preview-info">
            <h2 style={{ margin: '0 0 6px' }}>{media.title}</h2>
            <p className="card-sub" style={{ margin: '0 0 4px', whiteSpace: 'normal' }}>
              {media.author}
            </p>
            <p className="card-sub" style={{ margin: '0 0 4px' }}>
              {[media.publisher, media.publicationYear || null].filter(Boolean).join(' · ')}
            </p>
            {media.series && (
              <p className="card-sub" style={{ margin: '0 0 4px' }}>
                Série : {media.series}
                {media.volume ? ` #${media.volume}` : ''}
              </p>
            )}
            <p className="card-sub" style={{ margin: 0 }}>
              Code-barres : {media.isbn}
            </p>
            {media.tags && (
              <div className="tag-list" style={{ marginTop: 10 }}>
                {media.tags
                  .split(',')
                  .map((t) => t.trim())
                  .filter(Boolean)
                  .map((tag) => (
                    <span key={tag} className="tag-pill">
                      {tag}
                    </span>
                  ))}
              </div>
            )}
          </div>
        </div>

        {media.summary && (
          <div className="summary-box">
            <div className="summary-label">Résumé</div>
            <p>{media.summary}</p>
          </div>
        )}

        <div style={{ marginTop: 18, display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="field">
            <label>Statut</label>
            <div className="chips">
              {STATUSES.map((s) => (
                <button
                  key={s}
                  type="button"
                  className={`chip ${status === s ? 'active' : ''}`}
                  onClick={() => setStatus(s)}
                >
                  {STATUS_LABELS[s]}
                </button>
              ))}
            </div>
          </div>

          <div className="field">
            <label>Note</label>
            <div className="row">
              {[1, 2, 3, 4, 5].map((n) => (
                <button
                  key={n}
                  type="button"
                  className="btn"
                  style={{ padding: '7px 11px' }}
                  onClick={() => setRating(rating === n ? 0 : n)}
                  aria-label={`${n} étoiles`}
                >
                  <Star
                    size={16}
                    fill={n <= rating ? 'var(--accent)' : 'none'}
                    color={n <= rating ? 'var(--accent-hover)' : 'var(--muted)'}
                  />
                </button>
              ))}
            </div>
          </div>

          <div className="form-grid" style={{ gridTemplateColumns: 'repeat(auto-fit, minmax(210px, 1fr))' }}>
            <div className="field">
              <label>
                <MapPin size={13} style={{ verticalAlign: '-2px', marginRight: 4 }} />
                Emplacement physique
              </label>
              <input
                className="input"
                list="katalog-locations"
                value={location}
                onChange={(e) => setLocation(e.target.value)}
                placeholder="Ex. Salon · Étagère 2, Bac Vinyles…"
              />
              {existingLocations.length > 0 && (
                <datalist id="katalog-locations">
                  {existingLocations.map((loc) => (
                    <option key={loc} value={loc} />
                  ))}
                </datalist>
              )}
            </div>

            <div className="field">
              <label>
                <HandHeart size={13} style={{ verticalAlign: '-2px', marginRight: 4 }} />
                Prêté à
                {userMedia.loanedTo && loanedDays !== null ? ` (depuis ${loanedDays} j)` : ''}
              </label>
              <div className="row" style={{ gap: 6 }}>
                <input
                  className="input"
                  style={{ flex: 1, minWidth: 0 }}
                  value={loanedTo}
                  onChange={(e) => setLoanedTo(e.target.value)}
                  placeholder="Nom de la personne…"
                />
                {loanedTo.trim() && (
                  <button
                    type="button"
                    className="btn"
                    style={{ padding: '8px 10px' }}
                    onClick={() => setLoanedTo('')}
                    title="Marquer comme rendu"
                    aria-label="Marquer comme rendu"
                  >
                    <RotateCcw size={14} />
                  </button>
                )}
              </div>
            </div>
          </div>

          <div className="form-grid" style={{ gridTemplateColumns: '2fr 1fr' }}>
            <div className="field">
              <label>Série / Collection</label>
              <input
                className="input"
                list="katalog-series"
                value={series}
                onChange={(e) => setSeries(e.target.value)}
                placeholder="Ex. Blacksad, Dune, Akira…"
              />
              {existingSeries.length > 0 && (
                <datalist id="katalog-series">
                  {existingSeries.map((s) => (
                    <option key={s} value={s} />
                  ))}
                </datalist>
              )}
            </div>
            <div className="field">
              <label>Tome / Vol.</label>
              <input
                className="input"
                value={volume}
                onChange={(e) => setVolume(e.target.value)}
                placeholder="Ex. 1, 2, 3…"
              />
            </div>
          </div>

          <div className="field">
            <label>Notes / Avis</label>
            <textarea
              className="textarea"
              rows={3}
              value={review}
              onChange={(e) => setReview(e.target.value)}
              placeholder="Impressions, édition, état du vinyle/album..."
            />
          </div>

          {collections.length > 0 && onToggleCollection && (
            <div className="field">
              <label>
                <FolderHeart size={13} style={{ verticalAlign: '-2px', marginRight: 4 }} />
                Collections / Ambiances
              </label>
              <div className="chips">
                {collections.map((col) => {
                  const inCol = col.bookIds.includes(media.id);
                  return (
                    <button
                      key={col.id}
                      type="button"
                      className={`chip ${inCol ? 'active' : ''}`}
                      onClick={() => onToggleCollection(col.id, media.id, inCol)}
                    >
                      {inCol ? '✓ ' : '+ '}
                      {col.name}
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          {crossMediaPairings.length > 0 && (
            <div className="pairing-box">
              <div className="summary-label" style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                {isMusic ? <BookOpen size={13} color="var(--accent-sky)" /> : <Disc3 size={13} color="var(--accent-hover)" />}
                {isMusic ? 'À lire en écoutant ce disque' : 'À écouter en lisant ce titre'}
              </div>
              <div className="pairing-list">
                {crossMediaPairings.map((p) => (
                  <button
                    key={p.userMedia.id}
                    type="button"
                    className="pairing-item"
                    onClick={() => onSelectEntry?.(p)}
                  >
                    <div className="pairing-thumb">
                      <MediaCover coverUrl={p.media.coverUrl} title={p.media.title} type={p.media.type} />
                    </div>
                    <div style={{ minWidth: 0, textAlign: 'left' }}>
                      <div className="pairing-title">{p.media.title}</div>
                      <div className="card-sub">{p.media.author}</div>
                    </div>
                  </button>
                ))}
              </div>
            </div>
          )}

          <div className="row" style={{ justifyContent: 'space-between', marginTop: 4 }}>
            <button
              type="button"
              className="btn btn-danger"
              disabled={saving}
              onClick={handleDelete}
            >
              <Trash2 size={15} />
              {confirmDelete ? 'Confirmer la suppression' : 'Retirer'}
            </button>
            <div className="row">
              <button className="btn" onClick={onClose}>
                Annuler
              </button>
              <button className="btn btn-primary" disabled={saving} onClick={handleSave}>
                Enregistrer
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
