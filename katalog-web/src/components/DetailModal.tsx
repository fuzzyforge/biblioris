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

import { useState } from 'react';
import { Star, X } from 'lucide-react';
import { api } from '../api';
import {
  MEDIA_LABELS,
  SOURCE_LABELS,
  STATUS_LABELS,
  type LibraryEntry,
  type ReadStatus,
} from '../types';

interface DetailModalProps {
  entry: LibraryEntry;
  onClose: () => void;
  onUpdated: () => void;
  onError: (msg: string) => void;
}

const STATUSES: ReadStatus[] = ['TO_READ', 'READING', 'READ'];

export function DetailModal({ entry, onClose, onUpdated, onError }: DetailModalProps) {
  const { media, userMedia } = entry;
  const [status, setStatus] = useState<ReadStatus>(userMedia.status);
  const [rating, setRating] = useState<number>(userMedia.rating ?? 0);
  const [review, setReview] = useState<string>(userMedia.review ?? '');
  const [saving, setSaving] = useState(false);

  const handleSave = async () => {
    setSaving(true);
    try {
      await api.updateLibraryEntry(userMedia.id, {
        status,
        rating: rating > 0 ? rating : null,
        review: review.trim() || null,
      });
      onUpdated();
      onClose();
    } catch (err) {
      onError(err instanceof Error ? err.message : 'Erreur lors de la sauvegarde');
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
          <button className="btn" onClick={onClose} aria-label="Fermer">
            <X size={16} />
          </button>
        </div>

        <div className="preview" style={{ marginTop: 0, paddingTop: 0, borderTop: 'none' }}>
          {media.coverUrl && (
            <div className="preview-cover">
              <img src={media.coverUrl} alt={media.title} />
            </div>
          )}
          <div className="preview-info">
            <h2 style={{ margin: '0 0 6px' }}>{media.title}</h2>
            <p className="card-sub" style={{ margin: '0 0 4px' }}>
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
          </div>
        </div>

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
                  style={{ padding: '6px 10px' }}
                  onClick={() => setRating(rating === n ? 0 : n)}
                  aria-label={`${n} étoiles`}
                >
                  <Star
                    size={16}
                    fill={n <= rating ? 'var(--accent)' : 'none'}
                    color={n <= rating ? 'var(--accent)' : 'var(--muted)'}
                  />
                </button>
              ))}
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

          <div className="row" style={{ justifyContent: 'flex-end' }}>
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
  );
}
