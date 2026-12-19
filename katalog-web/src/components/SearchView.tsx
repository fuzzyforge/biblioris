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

import { useEffect, useRef, useState } from 'react';
import {
  Check,
  Heart,
  Loader2,
  Plus,
  Search,
  SlidersHorizontal,
  Sparkles,
  Tag,
  X,
} from 'lucide-react';
import { api } from '../api';
import { MEDIA_LABELS, SOURCE_LABELS, type MediaItem, type MediaType, type SourceInfo } from '../types';
import { MediaCover } from './MediaCover';

interface SearchViewProps {
  libraryIsbns: Set<string>;
  wishlistIsbns: Set<string>;
  initialQuery?: { q: string; type?: MediaType | '' } | null;
  onInitialQueryConsumed?: () => void;
  onAdded: (message: string) => void;
  onError: (message: string) => void;
}

type SourceLoadState = 'loading' | 'done' | 'error';

const MEDIA_TYPES: MediaType[] = ['BOOK', 'BD', 'COMICS', 'CD', 'VINYL'];

const LANGUAGES: { code: string; label: string }[] = [
  { code: '', label: 'Toutes langues' },
  { code: 'fr', label: 'Français' },
  { code: 'en', label: 'Anglais' },
  { code: 'es', label: 'Espagnol' },
  { code: 'de', label: 'Allemand' },
  { code: 'it', label: 'Italien' },
  { code: 'pt', label: 'Portugais' },
  { code: 'ja', label: 'Japonais' },
];

const QUICK_GENRES: { label: string; genre: string; type?: MediaType }[] = [
  { label: 'Science-Fiction', genre: 'Science Fiction', type: 'BOOK' },
  { label: 'Fantasy', genre: 'Fantasy', type: 'BOOK' },
  { label: 'Polar / Thriller', genre: 'Mystery', type: 'BOOK' },
  { label: 'Bande dessinée', genre: 'Comics', type: 'BD' },
  { label: 'Histoire', genre: 'History', type: 'BOOK' },
  { label: 'Doom Metal', genre: 'doom metal', type: 'VINYL' },
  { label: 'Stoner Rock', genre: 'stoner rock', type: 'VINYL' },
  { label: 'Jazz', genre: 'jazz', type: 'VINYL' },
];

function dedupeKey(item: MediaItem): string {
  const cleanIsbn = item.isbn?.replace(/[\s-]+/g, '') ?? '';
  if (/^(978|979)\d{10}$/.test(cleanIsbn) || /^\d{9}[\dX]$/.test(cleanIsbn)) {
    return `isbn:${cleanIsbn}`;
  }
  const t = item.title.toLowerCase().replace(/[^a-z0-9]/g, '');
  const a = (item.author ?? '').toLowerCase().replace(/[^a-z0-9]/g, '');
  return `ta:${t}|${a}`;
}

function mergeProgressive(existing: MediaItem[], incoming: MediaItem[], maxItems = 24): MediaItem[] {
  const byKey = new Map<string, MediaItem>();
  for (const item of existing) {
    byKey.set(dedupeKey(item), item);
  }
  for (const item of incoming) {
    const key = dedupeKey(item);
    const prev = byKey.get(key);
    if (!prev) {
      if (byKey.size < maxItems) {
        byKey.set(key, item);
      }
    } else {
      byKey.set(key, {
        ...prev,
        coverUrl: prev.coverUrl || item.coverUrl,
        summary: prev.summary || item.summary,
        tags: prev.tags || item.tags,
        publisher: prev.publisher || item.publisher,
        publicationYear: prev.publicationYear || item.publicationYear,
      });
    }
  }
  return [...byKey.values()];
}

export function SearchView({
  libraryIsbns,
  wishlistIsbns,
  initialQuery,
  onInitialQueryConsumed,
  onAdded,
  onError,
}: SearchViewProps) {
  const [query, setQuery] = useState('');
  const [author, setAuthor] = useState('');
  const [year, setYear] = useState('');
  const [genre, setGenre] = useState('');
  const [lang, setLang] = useState('');
  const [mediaType, setMediaType] = useState<MediaType | ''>('');
  const [filtersOpen, setFiltersOpen] = useState(false);

  const [results, setResults] = useState<MediaItem[]>([]);
  const [searched, setSearched] = useState(false);
  const [sourceStates, setSourceStates] = useState<Record<string, SourceLoadState>>({});
  const [customSources, setCustomSources] = useState<SourceInfo[]>([]);
  const [busyKey, setBusyKey] = useState<string | null>(null);
  const [preview, setPreview] = useState<MediaItem | null>(null);

  // Auto-complétion en direct (type-ahead)
  const [suggestions, setSuggestions] = useState<MediaItem[]>([]);
  const [suggestionsOpen, setSuggestionsOpen] = useState(false);
  const [suggestLoading, setSuggestLoading] = useState(false);
  const inputFocusedRef = useRef(false);

  const searchAbortRef = useRef<AbortController | null>(null);
  const suggestAbortRef = useRef<AbortController | null>(null);

  const isLoadingAny = Object.values(sourceStates).some((s) => s === 'loading');

  useEffect(() => {
    api
      .getSources()
      .then((list) => setCustomSources(list.filter((s) => s.custom && s.supportsSearch)))
      .catch(() => {});
  }, []);

  useEffect(() => {
    return () => {
      searchAbortRef.current?.abort();
      suggestAbortRef.current?.abort();
    };
  }, []);

  useEffect(() => {
    if (!preview) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setPreview(null);
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [preview]);

  // Auto-complétion debounced (350 ms) dès 3 caractères
  useEffect(() => {
    const trimmed = query.trim();
    if (trimmed.length < 3 || !inputFocusedRef.current) {
      setSuggestions([]);
      setSuggestionsOpen(false);
      setSuggestLoading(false);
      return;
    }
    const timer = window.setTimeout(async () => {
      suggestAbortRef.current?.abort();
      const ctrl = new AbortController();
      suggestAbortRef.current = ctrl;
      setSuggestLoading(true);
      const isMusic = mediaType === 'CD' || mediaType === 'VINYL';
      const fastSource = isMusic ? 'itunes-music' : lang === 'fr' ? 'bnf' : 'itunes';
      try {
        const items = await api.searchCatalog(
          { q: trimmed, type: mediaType, lang, source: fastSource, limit: 5 },
          ctrl.signal
        );
        if (!ctrl.signal.aborted && inputFocusedRef.current) {
          setSuggestions(items.slice(0, 5));
          setSuggestionsOpen(items.length > 0);
        }
      } catch {
        // ignore abort or transient error in autocomplete
      } finally {
        if (!ctrl.signal.aborted) setSuggestLoading(false);
      }
    }, 350);
    return () => window.clearTimeout(timer);
  }, [query, mediaType, lang]);

  useEffect(() => {
    if (!initialQuery?.q) return;
    setQuery(initialQuery.q);
    const t = initialQuery.type ?? '';
    setMediaType(t);
    setAuthor('');
    setYear('');
    setGenre('');
    onInitialQueryConsumed?.();
    runSearch({ q: initialQuery.q, author: '', year: '', genre: '', type: t });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialQuery]);

  const activeFiltersCount = [author.trim(), year.trim(), genre.trim(), lang.trim()].filter(Boolean).length;

  const computeTargetSources = (type: MediaType | '', selectedLang: string): string[] => {
    const isMusic = type === 'CD' || type === 'VINYL';
    let list: string[];
    if (isMusic) {
      list = ['itunes-music', 'musicbrainz'];
    } else if (type === '') {
      list = selectedLang === 'fr'
        ? ['bnf', 'itunes', 'google-books', 'openlibrary', 'musicbrainz']
        : ['itunes', 'bnf', 'google-books', 'openlibrary', 'musicbrainz'];
    } else {
      list = selectedLang === 'fr'
        ? ['bnf', 'itunes', 'google-books', 'openlibrary']
        : ['itunes', 'bnf', 'google-books', 'openlibrary'];
    }
    for (const c of customSources) {
      const ok = isMusic ? c.kind !== 'BOOK' : c.kind !== 'MUSIC';
      if (ok && !list.includes(c.id)) list.push(c.id);
    }
    return list;
  };

  const runSearch = (overrides?: {
    q?: string;
    author?: string;
    year?: string;
    genre?: string;
    lang?: string;
    type?: MediaType | '';
  }) => {
    const params = {
      q: overrides?.q !== undefined ? overrides.q : query,
      author: overrides?.author !== undefined ? overrides.author : author,
      year: overrides?.year !== undefined ? overrides.year : year,
      genre: overrides?.genre !== undefined ? overrides.genre : genre,
      lang: overrides?.lang !== undefined ? overrides.lang : lang,
      type: overrides?.type !== undefined ? overrides.type : mediaType,
    };
    if (!params.q.trim() && !params.author.trim() && !params.genre.trim() && !params.year.trim()) {
      onError('Saisis au moins un critère (titre, auteur, genre ou année)');
      return;
    }

    searchAbortRef.current?.abort();
    suggestAbortRef.current?.abort();
    setSuggestionsOpen(false);

    const ctrl = new AbortController();
    searchAbortRef.current = ctrl;

    const sources = computeTargetSources(params.type, params.lang);
    const initialStates: Record<string, SourceLoadState> = {};
    for (const s of sources) initialStates[s] = 'loading';

    setResults([]);
    setSearched(true);
    setSourceStates(initialStates);

    for (const src of sources) {
      const limit = src === 'musicbrainz' && params.type === '' ? 4 : 12;
      api
        .searchCatalog({ ...params, source: src, limit }, ctrl.signal)
        .then((items) => {
          if (ctrl.signal.aborted) return;
          if (items.length > 0) {
            setResults((prev) => mergeProgressive(prev, items));
          }
          setSourceStates((prev) => ({ ...prev, [src]: 'done' }));
        })
        .catch(() => {
          if (ctrl.signal.aborted) return;
          setSourceStates((prev) => ({ ...prev, [src]: 'error' }));
        });
    }
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    runSearch();
  };

  const handleTagClick = (tag: string, forcedType?: MediaType) => {
    setGenre(tag);
    setFiltersOpen(true);
    const nextType = forcedType ?? mediaType;
    if (forcedType) setMediaType(forcedType);
    setPreview(null);
    runSearch({ genre: tag, type: nextType });
  };

  const handleTypeChange = (nextType: MediaType | '') => {
    setMediaType(nextType);
    if (query.trim() || author.trim() || genre.trim() || year.trim()) {
      runSearch({ type: nextType });
    }
  };

  const handleLangChange = (nextLang: string) => {
    setLang(nextLang);
    if (query.trim() || author.trim() || genre.trim() || year.trim()) {
      runSearch({ lang: nextLang });
    }
  };

  const resetFilters = () => {
    searchAbortRef.current?.abort();
    suggestAbortRef.current?.abort();
    setQuery('');
    setAuthor('');
    setYear('');
    setGenre('');
    setLang('');
    setMediaType('');
    setResults([]);
    setSuggestions([]);
    setSuggestionsOpen(false);
    setSourceStates({});
    setSearched(false);
  };

  const handleAdd = async (item: MediaItem, destination: 'library' | 'wishlist') => {
    const key = `${destination}:${item.isbn}`;
    setBusyKey(key);
    try {
      const saved = await api.saveCatalogItem({
        isbn: item.isbn,
        title: item.title,
        author: item.author,
        publisher: item.publisher,
        coverUrl: item.coverUrl,
        type: item.type,
        publicationYear: item.publicationYear,
        series: item.series,
        volume: item.volume,
        source: item.source ?? 'manual',
        summary: item.summary ?? null,
        tags: item.tags ?? null,
      });
      if (destination === 'library') {
        await api.addToLibrary(saved.id);
        onAdded(`« ${saved.title} » ajouté à ta bibliothèque`);
      } else {
        await api.addToWishlist(saved.id);
        onAdded(`« ${saved.title} » ajouté à ta wishlist`);
      }
    } catch (err) {
      onError(err instanceof Error ? err.message : "Erreur lors de l'ajout");
    } finally {
      setBusyKey(null);
    }
  };

  const splitTags = (raw?: string | null): string[] =>
    raw
      ? raw
          .split(',')
          .map((t) => t.trim())
          .filter(Boolean)
      : [];

  const sourceLabel = (srcId: string): string => {
    if (srcId === 'itunes-music') return 'Apple Music';
    return SOURCE_LABELS[srcId] ?? customSources.find((c) => c.id === srcId)?.name ?? srcId;
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      <form className="panel" onSubmit={handleSubmit}>
        <div className="search-row">
          <div className="search-box-wrap">
            <div className="search-box">
              {suggestLoading ? (
                <Loader2 size={18} className="spin" color="var(--accent-sky)" />
              ) : (
                <Search size={18} color="var(--muted)" />
              )}
              <input
                placeholder="Rechercher par titre, série, artiste…"
                value={query}
                onFocus={() => {
                  inputFocusedRef.current = true;
                  if (suggestions.length > 0) setSuggestionsOpen(true);
                }}
                onBlur={() => {
                  inputFocusedRef.current = false;
                  window.setTimeout(() => setSuggestionsOpen(false), 180);
                }}
                onChange={(e) => setQuery(e.target.value)}
              />
              {query && (
                <button
                  type="button"
                  className="search-clear"
                  onClick={() => {
                    setQuery('');
                    setSuggestions([]);
                    setSuggestionsOpen(false);
                  }}
                  aria-label="Effacer le texte"
                >
                  <X size={16} />
                </button>
              )}
            </div>

            {suggestionsOpen && suggestions.length > 0 && (
              <div className="autocomplete-dropdown" role="listbox">
                {suggestions.map((item) => (
                  <button
                    key={`sug-${item.source}-${item.isbn}`}
                    type="button"
                    className="autocomplete-item"
                    onMouseDown={(e) => {
                      e.preventDefault();
                      setSuggestionsOpen(false);
                      setPreview(item);
                    }}
                  >
                    <div className="autocomplete-thumb">
                      <MediaCover coverUrl={item.coverUrl} title={item.title} type={item.type} />
                    </div>
                    <div className="autocomplete-info">
                      <div className="autocomplete-title">{item.title}</div>
                      <div className="card-sub">
                        {item.author}
                        {item.publicationYear ? ` · ${item.publicationYear}` : ''}
                      </div>
                    </div>
                    <span className="chip" style={{ padding: '2px 8px', fontSize: '0.7rem' }}>
                      {MEDIA_LABELS[item.type] ?? item.type}
                    </span>
                  </button>
                ))}
              </div>
            )}
          </div>

          <button
            type="button"
            className={`btn ${filtersOpen || activeFiltersCount > 0 ? 'btn-filter-active' : ''}`}
            onClick={() => setFiltersOpen((v) => !v)}
          >
            <SlidersHorizontal size={16} />
            Filtres{activeFiltersCount > 0 ? ` (${activeFiltersCount})` : ''}
          </button>
          <button type="submit" className="btn btn-primary">
            {isLoadingAny ? <Loader2 size={16} className="spin" /> : <Search size={16} />}
            Rechercher
          </button>
        </div>

        <div className="chips" style={{ marginTop: 12 }}>
          <button
            type="button"
            className={`chip ${mediaType === '' ? 'active' : ''}`}
            onClick={() => handleTypeChange('')}
          >
            Tous
          </button>
          {MEDIA_TYPES.map((t) => (
            <button
              key={t}
              type="button"
              className={`chip ${mediaType === t ? 'active' : ''}`}
              onClick={() => handleTypeChange(t)}
            >
              {MEDIA_LABELS[t]}
            </button>
          ))}
          <select
            className="select"
            style={{ padding: '5px 10px', fontSize: '0.82rem', borderRadius: 999 }}
            value={lang}
            onChange={(e) => handleLangChange(e.target.value)}
            aria-label="Filtrer par langue"
          >
            {LANGUAGES.map((l) => (
              <option key={l.code || 'all'} value={l.code}>
                {l.label}
              </option>
            ))}
          </select>
          {(query || activeFiltersCount > 0 || mediaType !== '') && (
            <button
              type="button"
              className="chip"
              onClick={resetFilters}
              style={{ marginLeft: 'auto', color: 'var(--muted)' }}
            >
              Réinitialiser
            </button>
          )}
        </div>

        {filtersOpen && (
          <div className="search-filters-grid">
            <div className="field">
              <label>Auteur / Artiste</label>
              <input
                className="input"
                placeholder="Frank Herbert, Sleep, Moebius…"
                value={author}
                onChange={(e) => setAuthor(e.target.value)}
              />
            </div>
            <div className="field">
              <label>Année</label>
              <input
                className="input"
                type="number"
                min="1800"
                max="2100"
                placeholder="1965"
                value={year}
                onChange={(e) => setYear(e.target.value)}
              />
            </div>
            <div className="field">
              <label>Genre / Tag</label>
              <input
                className="input"
                placeholder="Science Fiction, Doom Metal, Polar…"
                value={genre}
                onChange={(e) => setGenre(e.target.value)}
              />
            </div>
          </div>
        )}
      </form>

      {!searched && !isLoadingAny && (
        <div className="panel discover-welcome">
          <div className="discover-welcome-head">
            <Sparkles size={18} color="var(--accent-hover)" />
            <span>Explorer par genre ou ambiance</span>
          </div>
          <p className="card-sub" style={{ whiteSpace: 'normal', margin: '0 0 14px' }}>
            Cherche en direct dans BnF, Apple Books, Google Books, Open Library et MusicBrainz — les résultats apparaissent au fil de l’eau dès qu’une source répond.
          </p>
          <div className="chips">
            {QUICK_GENRES.map((item) => (
              <button
                key={item.label}
                type="button"
                className="chip"
                onClick={() => handleTagClick(item.genre, item.type)}
              >
                <Tag size={12} style={{ marginRight: 5, verticalAlign: '-1px' }} />
                {item.label}
              </button>
            ))}
          </div>
        </div>
      )}

      {searched && Object.keys(sourceStates).length > 0 && (
        <div className="source-progress">
          {Object.entries(sourceStates).map(([src, state]) => (
            <span key={src} className={`source-pill ${state}`}>
              {state === 'loading' && <Loader2 size={11} className="spin" />}
              {state === 'done' && <Check size={11} />}
              {sourceLabel(src)}
            </span>
          ))}
        </div>
      )}

      {isLoadingAny && results.length === 0 && (
        <div className="empty">
          <Loader2 size={24} className="spin" style={{ marginBottom: 8, color: 'var(--accent-sky)' }} />
          <div>Recherche en direct dans les catalogues…</div>
        </div>
      )}

      {searched && !isLoadingAny && results.length === 0 && (
        <div className="empty">
          <p>Aucun résultat trouvé pour cette recherche.</p>
          <p className="card-sub" style={{ whiteSpace: 'normal' }}>
            Essaie un titre plus court, retire un filtre (ex. l’année ou la langue), ou passe en saisie manuelle.
          </p>
        </div>
      )}

      {results.length > 0 && (
        <>
          <div className="search-results-meta">
            <span>
              <strong>{results.length}</strong> résultat{results.length > 1 ? 's' : ''}
              {isLoadingAny ? ' (autres sources en cours…)' : ''}
            </span>
            <span className="card-sub">Clique sur une fiche pour lire le résumé complet, ou sur un tag pour explorer</span>
          </div>

          <div className="search-grid">
            {results.map((item) => {
              const inLibrary = libraryIsbns.has(item.isbn);
              const inWishlist = wishlistIsbns.has(item.isbn);
              const tags = splitTags(item.tags).slice(0, 4);
              const isMusic = item.type === 'CD' || item.type === 'VINYL';
              const metaLine = [item.publisher, item.publicationYear || null]
                .filter(Boolean)
                .join(' · ');

              return (
                <article
                  key={`${item.source ?? 'src'}-${item.isbn}`}
                  className="search-card"
                  onClick={() => setPreview(item)}
                >
                  <div className={`search-card-cover ${isMusic ? 'square' : ''}`}>
                    <MediaCover coverUrl={item.coverUrl} title={item.title} type={item.type} showFallbackTitle />
                    <span className="badge-type" data-type={item.type}>
                      {MEDIA_LABELS[item.type] ?? item.type}
                    </span>
                    {item.source && (
                      <span className="badge-source">
                        {SOURCE_LABELS[item.source] ?? item.source}
                      </span>
                    )}
                  </div>

                  <div className="search-card-body">
                    <div className="search-card-title">{item.title}</div>
                    <div className="search-card-author">{item.author}</div>
                    {metaLine && <div className="search-card-meta">{metaLine}</div>}

                    {tags.length > 0 && (
                      <div className="tag-list">
                        {tags.map((tag) => (
                          <button
                            key={tag}
                            type="button"
                            className="tag-pill clickable"
                            onClick={(e) => {
                              e.stopPropagation();
                              handleTagClick(tag);
                            }}
                            title={`Explorer le genre « ${tag} »`}
                          >
                            {tag}
                          </button>
                        ))}
                      </div>
                    )}

                    {item.summary && <p className="search-card-summary">{item.summary}</p>}

                    <div
                      className="search-card-actions"
                      onClick={(e) => e.stopPropagation()}
                    >
                      <button
                        type="button"
                        className={`btn ${inLibrary ? 'btn-added' : 'btn-primary'}`}
                        disabled={inLibrary || busyKey !== null}
                        onClick={() => handleAdd(item, 'library')}
                      >
                        {inLibrary ? <Check size={14} /> : <Plus size={14} />}
                        {inLibrary ? 'Ajouté' : 'Bibliothèque'}
                      </button>
                      <button
                        type="button"
                        className={`btn ${inWishlist ? 'btn-added' : ''}`}
                        disabled={inWishlist || busyKey !== null}
                        onClick={() => handleAdd(item, 'wishlist')}
                        title="Ajouter à la wishlist"
                        aria-label="Ajouter à la wishlist"
                      >
                        {inWishlist ? <Check size={14} /> : <Heart size={14} />}
                      </button>
                    </div>
                  </div>
                </article>
              );
            })}
          </div>
        </>
      )}

      {preview && (
        <div className="modal-backdrop" onClick={() => setPreview(null)}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <div className="row" style={{ justifyContent: 'space-between', marginBottom: 14 }}>
              <div className="row">
                <span className="chip active">{MEDIA_LABELS[preview.type] ?? preview.type}</span>
                {preview.source && (
                  <span className="chip">{SOURCE_LABELS[preview.source] ?? preview.source}</span>
                )}
              </div>
              <button
                type="button"
                className="btn"
                style={{ padding: '7px 9px' }}
                onClick={() => setPreview(null)}
                aria-label="Fermer"
              >
                <X size={16} />
              </button>
            </div>

            <div className="preview" style={{ marginTop: 0, paddingTop: 0, borderTop: 'none' }}>
              <div
                className="preview-cover"
                style={{
                  aspectRatio: preview.type === 'CD' || preview.type === 'VINYL' ? '1 / 1' : '3 / 4',
                }}
              >
                <MediaCover coverUrl={preview.coverUrl} title={preview.title} type={preview.type} />
              </div>
              <div className="preview-info">
                <h2 style={{ margin: '0 0 6px' }}>{preview.title}</h2>
                <p className="card-sub" style={{ margin: '0 0 4px', whiteSpace: 'normal' }}>
                  {preview.author}
                </p>
                <p className="card-sub" style={{ margin: '0 0 4px' }}>
                  {[preview.publisher, preview.publicationYear || null].filter(Boolean).join(' · ')}
                </p>
                <p className="card-sub" style={{ margin: 0 }}>
                  Identifiant : {preview.isbn}
                </p>
                {splitTags(preview.tags).length > 0 && (
                  <div className="tag-list" style={{ marginTop: 10 }}>
                    {splitTags(preview.tags).map((tag) => (
                      <button
                        key={tag}
                        type="button"
                        className="tag-pill clickable"
                        onClick={() => handleTagClick(tag)}
                      >
                        {tag}
                      </button>
                    ))}
                  </div>
                )}
              </div>
            </div>

            {preview.summary && (
              <div className="summary-box">
                <div className="summary-label">Résumé</div>
                <p>{preview.summary}</p>
              </div>
            )}

            <div className="row" style={{ marginTop: 18 }}>
              <button
                type="button"
                className={`btn ${libraryIsbns.has(preview.isbn) ? 'btn-added' : 'btn-primary'}`}
                style={{ flex: 1 }}
                disabled={libraryIsbns.has(preview.isbn) || busyKey !== null}
                onClick={() => handleAdd(preview, 'library')}
              >
                {libraryIsbns.has(preview.isbn) ? <Check size={16} /> : <Plus size={16} />}
                {libraryIsbns.has(preview.isbn) ? 'Déjà dans ma bibliothèque' : 'Ajouter à ma bibliothèque'}
              </button>
              <button
                type="button"
                className={`btn ${wishlistIsbns.has(preview.isbn) ? 'btn-added' : ''}`}
                disabled={wishlistIsbns.has(preview.isbn) || busyKey !== null}
                onClick={() => handleAdd(preview, 'wishlist')}
              >
                {wishlistIsbns.has(preview.isbn) ? <Check size={16} /> : <Heart size={16} />}
                {wishlistIsbns.has(preview.isbn) ? 'Dans ma wishlist' : 'Wishlist'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
