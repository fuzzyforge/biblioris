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

import { useMemo } from 'react';
import { CheckCircle2, Layers, Search } from 'lucide-react';
import { MEDIA_LABELS, type LibraryEntry, type MediaType } from '../types';
import { MediaCover } from './MediaCover';

interface SeriesViewProps {
  library: LibraryEntry[];
  onSelectEntry: (entry: LibraryEntry) => void;
  onSearchMissing: (series: string, volumeNumber: number, type: MediaType) => void;
}

interface SeriesGroup {
  name: string;
  author: string;
  type: MediaType;
  entries: LibraryEntry[];
  byNumber: Map<number, LibraryEntry>;
  unnumbered: LibraryEntry[];
  maxVolume: number;
  missingNumbers: number[];
}

function parseVolumeNumber(raw?: string | null): number | null {
  if (!raw) return null;
  const match = raw.match(/\d+/);
  if (!match) return null;
  const n = parseInt(match[0], 10);
  return Number.isFinite(n) && n > 0 && n <= 500 ? n : null;
}

export function SeriesView({ library, onSelectEntry, onSearchMissing }: SeriesViewProps) {
  const groups = useMemo<SeriesGroup[]>(() => {
    const map = new Map<string, LibraryEntry[]>();
    for (const entry of library) {
      const s = entry.media.series?.trim();
      if (!s) continue;
      const key = s.toLowerCase();
      const list = map.get(key) ?? [];
      list.push(entry);
      map.set(key, list);
    }

    const result: SeriesGroup[] = [];
    for (const entries of map.values()) {
      const byNumber = new Map<number, LibraryEntry>();
      const unnumbered: LibraryEntry[] = [];
      let maxVolume = 0;

      for (const e of entries) {
        const num = parseVolumeNumber(e.media.volume);
        if (num !== null) {
          if (!byNumber.has(num)) byNumber.set(num, e);
          if (num > maxVolume) maxVolume = num;
        } else {
          unnumbered.push(e);
        }
      }

      const missingNumbers: number[] = [];
      for (let i = 1; i <= maxVolume; i++) {
        if (!byNumber.has(i)) missingNumbers.push(i);
      }

      const first = entries[0];
      result.push({
        name: first.media.series!.trim(),
        author: first.media.author,
        type: first.media.type,
        entries,
        byNumber,
        unnumbered,
        maxVolume,
        missingNumbers,
      });
    }

    return result.sort((a, b) => {
      // Séries avec tomes manquants en premier, puis ordre alphabétique
      if (a.missingNumbers.length !== b.missingNumbers.length) {
        return b.missingNumbers.length - a.missingNumbers.length;
      }
      return a.name.localeCompare(b.name, 'fr');
    });
  }, [library]);

  if (groups.length === 0) {
    return (
      <div className="empty">
        <Layers size={28} style={{ color: 'var(--accent-violet)', marginBottom: 8 }} />
        <p style={{ margin: '0 0 6px' }}>Aucune série renseignée dans ta bibliothèque.</p>
        <p className="card-sub" style={{ whiteSpace: 'normal', margin: 0 }}>
          Ouvre une fiche de ta bibliothèque et renseigne les champs <strong>Série</strong> et <strong>Tome</strong> pour suivre automatiquement tes collections et repérer les tomes manquants.
        </p>
      </div>
    );
  }

  return (
    <div className="series-list">
      {groups.map((group) => {
        const ownedCount = group.byNumber.size;
        const totalExpected = Math.max(group.maxVolume, ownedCount);
        const pct = totalExpected > 0 ? Math.round((ownedCount / totalExpected) * 100) : 100;
        const isComplete = group.missingNumbers.length === 0 && group.maxVolume > 0;
        const nextVol = group.maxVolume + 1;
        const coverEntry = group.byNumber.get(1) ?? group.entries[0];

        return (
          <section key={group.name} className="panel series-card">
            <div className="series-card-head">
              <div className="series-thumb">
                <MediaCover
                  coverUrl={coverEntry.media.coverUrl}
                  title={group.name}
                  type={group.type}
                />
              </div>
              <div className="series-head-info">
                <div className="row" style={{ gap: 8, marginBottom: 4 }}>
                  <h3 style={{ margin: 0 }}>{group.name}</h3>
                  <span className="chip active" style={{ padding: '2px 9px', fontSize: '0.72rem' }}>
                    {MEDIA_LABELS[group.type] ?? group.type}
                  </span>
                </div>
                <div className="card-sub" style={{ marginBottom: 10 }}>
                  {group.author} · {group.entries.length} exemplaire{group.entries.length > 1 ? 's' : ''}
                </div>

                {group.maxVolume > 0 && (
                  <div className="series-progress-wrap">
                    <div className="series-progress-bar">
                      <div
                        className={`series-progress-fill ${isComplete ? 'complete' : ''}`}
                        style={{ width: `${pct}%` }}
                      />
                    </div>
                    <span className="series-progress-label">
                      {isComplete ? (
                        <>
                          <CheckCircle2 size={14} color="var(--success)" />
                          1 → {group.maxVolume} complet
                        </>
                      ) : (
                        <>
                          {ownedCount}/{totalExpected} ·{' '}
                          <strong>
                            {group.missingNumbers.length} manquant{group.missingNumbers.length > 1 ? 's' : ''}
                          </strong>
                        </>
                      )}
                    </span>
                  </div>
                )}
              </div>
            </div>

            <div className="volume-pills">
              {Array.from({ length: group.maxVolume }, (_, idx) => idx + 1).map((num) => {
                const owned = group.byNumber.get(num);
                if (owned) {
                  return (
                    <button
                      key={num}
                      type="button"
                      className="vol-pill owned"
                      onClick={() => onSelectEntry(owned)}
                      title={`${owned.media.title} — Ouvrir la fiche`}
                    >
                      #{num}
                    </button>
                  );
                }
                return (
                  <button
                    key={num}
                    type="button"
                    className="vol-pill missing"
                    onClick={() => onSearchMissing(group.name, num, group.type)}
                    title={`Tome #${num} manquant — Cliquer pour le rechercher`}
                  >
                    <Search size={11} />
                    #{num} manquant
                  </button>
                );
              })}

              {group.unnumbered.map((entry) => (
                <button
                  key={entry.userMedia.id}
                  type="button"
                  className="vol-pill owned"
                  onClick={() => onSelectEntry(entry)}
                  title={entry.media.title}
                >
                  {entry.media.volume || entry.media.title}
                </button>
              ))}

              {group.maxVolume > 0 && (
                <button
                  type="button"
                  className="vol-pill next"
                  onClick={() => onSearchMissing(group.name, nextVol, group.type)}
                  title={`Chercher la suite : ${group.name} #${nextVol}`}
                >
                  <Search size={11} />
                  Suite #{nextVol} ?
                </button>
              )}
            </div>
          </section>
        );
      })}
    </div>
  );
}
