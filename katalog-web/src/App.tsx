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

import { lazy, Suspense, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Dices,
  FolderHeart,
  Gift,
  HandHeart,
  Heart,
  Layers,
  LayoutGrid,
  Library,
  LogIn,
  MapPin,
  Plus,
  ScanBarcode,
  Search,
  Star,
  Trash2,
  User,
  X,
} from 'lucide-react';
import { api } from './api';
import {
  fetchAuthConfig,
  getAccessToken,
  getUsernameFromToken,
  handleCallbackIfPresent,
  logout,
  startLogin,
  startPasskeySetup,
  type AuthConfig,
} from './auth';
import { DetailModal } from './components/DetailModal';
import { MediaCover } from './components/MediaCover';
import { loadPreferences, ProfileModal, savePreferences, type UserPreferences } from './components/ProfileModal';
import { SearchView } from './components/SearchView';
import { SeriesView } from './components/SeriesView';
import { ShareWishlistModal } from './components/ShareWishlistModal';
import { SurpriseModal } from './components/SurpriseModal';

const ScannerView = lazy(() =>
  import('./components/ScannerView').then((m) => ({ default: m.ScannerView }))
);
const PublicWishlistView = lazy(() =>
  import('./components/PublicWishlistView').then((m) => ({ default: m.PublicWishlistView }))
);
import {
  MEDIA_LABELS,
  SOURCE_LABELS,
  STATUS_LABELS,
  type LibraryEntry,
  type MediaCollection,
  type MediaItem,
  type MediaType,
  type ReadStatus,
  type WishlistEntry,
} from './types';

type Tab = 'library' | 'scanner' | 'wishlist';
type AddMode = 'search' | 'scan';
type SortKey = 'recent' | 'title' | 'author' | 'rating';
const MEDIA_TYPES: MediaType[] = ['BOOK', 'BD', 'COMICS', 'CD', 'VINYL'];

export function App() {
  const publicShareToken = useMemo(() => {
    const match = window.location.pathname.match(/^\/share\/([^/]+)\/?$/);
    return match ? decodeURIComponent(match[1]) : null;
  }, []);

  if (publicShareToken) {
    return (
      <Suspense fallback={<div className="app"><div className="empty">Chargement…</div></div>}>
        <PublicWishlistView token={publicShareToken} />
      </Suspense>
    );
  }

  return <AuthenticatedApp />;
}

function AuthenticatedApp() {
  const [tab, setTab] = useState<Tab>('library');
  const [libraryView, setLibraryView] = useState<'grid' | 'series'>('grid');
  const [addMode, setAddMode] = useState<AddMode>('search');
  const [pendingSearch, setPendingSearch] = useState<{ q: string; type?: MediaType | '' } | null>(null);
  const [surpriseOpen, setSurpriseOpen] = useState(false);
  const [shareOpen, setShareOpen] = useState(false);
  const [catalog, setCatalog] = useState<MediaItem[]>([]);
  const [library, setLibrary] = useState<LibraryEntry[]>([]);
  const [wishlist, setWishlist] = useState<WishlistEntry[]>([]);
  const [collections, setCollections] = useState<MediaCollection[]>([]);
  const [collectionFilter, setCollectionFilter] = useState<string>('ALL');
  const [newCollectionOpen, setNewCollectionOpen] = useState(false);
  const [newCollectionName, setNewCollectionName] = useState('');
  const [loading, setLoading] = useState(true);

  const [query, setQuery] = useState('');
  const [typeFilter, setTypeFilter] = useState<MediaType | 'ALL'>('ALL');
  const [statusFilter, setStatusFilter] = useState<ReadStatus | 'ALL'>('ALL');
  const [loanedOnly, setLoanedOnly] = useState(false);
  const [locationFilter, setLocationFilter] = useState<string>('ALL');
  const [sortBy, setSortBy] = useState<SortKey>('recent');
  const [selected, setSelected] = useState<LibraryEntry | null>(null);
  const [profileOpen, setProfileOpen] = useState(false);
  const [preferences, setPreferences] = useState<UserPreferences>(() => loadPreferences());
  const [toast, setToast] = useState<{ text: string; isError?: boolean } | null>(null);
  const [authConfig, setAuthConfig] = useState<AuthConfig | null>(null);
  const [authReady, setAuthReady] = useState(false);
  const [authError, setAuthError] = useState<string | null>(null);
  const [token, setToken] = useState<string | null>(() => getAccessToken());

  const toastTimerRef = useRef<number | null>(null);

  const notify = useCallback((text: string, isError = false) => {
    setToast({ text, isError });
    if (toastTimerRef.current !== null) {
      window.clearTimeout(toastTimerRef.current);
    }
    toastTimerRef.current = window.setTimeout(() => {
      setToast(null);
      toastTimerRef.current = null;
    }, 3500);
  }, []);

  const refresh = useCallback(async () => {
    setLoading(true);
    try {
      const [books, userBooks, wishItems, cols] = await Promise.all([
        api.getCatalog(),
        api.getUserLibrary(),
        api.getWishlist(),
        api.getCollections().catch(() => [] as MediaCollection[]),
      ]);
      const byId = new Map(books.map((b) => [b.id, b]));
      setCatalog(books);
      setCollections(cols);
      setLibrary(
        userBooks
          .map((um) => {
            const media = byId.get(um.bookId);
            return media ? { media, userMedia: um } : null;
          })
          .filter((e): e is LibraryEntry => e !== null)
      );
      setWishlist(
        wishItems
          .map((w) => {
            const media = byId.get(w.bookId);
            return media ? { media, wishlist: w } : null;
          })
          .filter((e): e is WishlistEntry => e !== null)
      );
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Impossible de joindre le backend', true);
    } finally {
      setLoading(false);
    }
  }, [notify]);

  useEffect(() => {
    (async () => {
      try {
        const cfg = await fetchAuthConfig();
        setAuthConfig(cfg);
        if (cfg.enabled) {
          const exchanged = await handleCallbackIfPresent(cfg);
          const currentToken = getAccessToken();
          if (exchanged) {
            setToken(currentToken);
          } else if (!currentToken) {
            await startLogin(cfg);
            return;
          }
        }
      } catch (err) {
        const msg = err instanceof Error ? err.message : 'Erreur SSO';
        setAuthError(msg);
        notify(msg, true);
      } finally {
        setAuthReady(true);
      }
    })();
  }, [notify]);

  useEffect(() => {
    if (!authReady) return;
    if (authConfig?.enabled && !token) {
      setLoading(false);
      return;
    }
    refresh();
  }, [authReady, authConfig, token, refresh]);

  const existingLocations = useMemo(() => {
    const locs = new Set<string>();
    for (const entry of library) {
      if (entry.userMedia.location?.trim()) {
        locs.add(entry.userMedia.location.trim());
      }
    }
    return [...locs].sort((a, b) => a.localeCompare(b, 'fr'));
  }, [library]);

  const existingSeries = useMemo(() => {
    const map = new Map<string, string>();
    for (const entry of library) {
      const s = entry.media.series?.trim();
      if (s && !map.has(s.toLowerCase())) {
        map.set(s.toLowerCase(), s);
      }
    }
    return [...map.values()].sort((a, b) => a.localeCompare(b, 'fr'));
  }, [library]);

  const activeCollectionBookIds = useMemo(() => {
    if (collectionFilter === 'ALL') return null;
    const col = collections.find((c) => c.id === collectionFilter);
    return col ? new Set(col.bookIds) : null;
  }, [collectionFilter, collections]);

  const filteredLibrary = useMemo(() => {
    const q = query.trim().toLowerCase();
    const filtered = library.filter(({ media, userMedia }) => {
      if (typeFilter !== 'ALL' && media.type !== typeFilter) return false;
      if (statusFilter !== 'ALL' && userMedia.status !== statusFilter) return false;
      if (loanedOnly && !userMedia.loanedTo?.trim()) return false;
      if (locationFilter !== 'ALL' && (userMedia.location?.trim() ?? '') !== locationFilter) return false;
      if (activeCollectionBookIds && !activeCollectionBookIds.has(media.id)) return false;
      if (!q) return true;
      return (
        media.title.toLowerCase().includes(q) ||
        media.author.toLowerCase().includes(q) ||
        (media.publisher?.toLowerCase().includes(q) ?? false) ||
        (userMedia.location?.toLowerCase().includes(q) ?? false) ||
        (userMedia.loanedTo?.toLowerCase().includes(q) ?? false) ||
        media.isbn.toLowerCase().includes(q)
      );
    });
    return [...filtered].sort((a, b) => {
      if (sortBy === 'title') return a.media.title.localeCompare(b.media.title, 'fr');
      if (sortBy === 'author') return a.media.author.localeCompare(b.media.author, 'fr');
      if (sortBy === 'rating') return (b.userMedia.rating ?? 0) - (a.userMedia.rating ?? 0);
      return (b.userMedia.addedAt ?? '').localeCompare(a.userMedia.addedAt ?? '');
    });
  }, [library, query, typeFilter, statusFilter, loanedOnly, locationFilter, activeCollectionBookIds, sortBy]);

  const stats = useMemo(() => {
    const finished = library.filter((e) => e.userMedia.status === 'READ').length;
    const inProgress = library.filter((e) => e.userMedia.status === 'READING').length;
    const loaned = library.filter((e) => Boolean(e.userMedia.loanedTo?.trim())).length;
    const rated = library.filter((e) => (e.userMedia.rating ?? 0) > 0);
    const avgRating =
      rated.length > 0
        ? (rated.reduce((sum, e) => sum + (e.userMedia.rating ?? 0), 0) / rated.length).toFixed(1)
        : null;
    return { total: library.length, finished, inProgress, loaned, avgRating };
  }, [library]);

  const moveWishlistToLibrary = async (entry: WishlistEntry) => {
    try {
      await api.addToLibrary(entry.media.id);
      await api.removeFromWishlist(entry.wishlist.id);
      notify(`« ${entry.media.title} » déplacé dans ta bibliothèque`);
      await refresh();
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Erreur', true);
    }
  };

  const removeWishlist = async (entry: WishlistEntry) => {
    try {
      await api.removeFromWishlist(entry.wishlist.id);
      notify(`« ${entry.media.title} » retiré de la wishlist`);
      await refresh();
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Erreur', true);
    }
  };

  const handleCreateCollection = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newCollectionName.trim()) return;
    try {
      await api.createCollection({ name: newCollectionName.trim() });
      setNewCollectionName('');
      setNewCollectionOpen(false);
      notify('Ambiance / collection créée !');
      await refresh();
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Erreur', true);
    }
  };

  const handleToggleCollection = async (collectionId: string, bookId: string, currentlyIn: boolean) => {
    try {
      if (currentlyIn) {
        await api.removeFromCollection(collectionId, bookId);
      } else {
        await api.addToCollection(collectionId, bookId);
      }
      await refresh();
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Erreur', true);
    }
  };

  const libraryIsbns = useMemo(() => new Set(library.map((e) => e.media.isbn)), [library]);
  const wishlistIsbns = useMemo(() => new Set(wishlist.map((e) => e.media.isbn)), [wishlist]);

  const navItems: { id: Tab; label: string; icon: typeof Library }[] = [
    { id: 'library', label: `Bibliothèque (${library.length})`, icon: Library },
    { id: 'scanner', label: 'Découvrir / Ajouter', icon: Search },
    { id: 'wishlist', label: `Wishlist (${wishlist.length})`, icon: Heart },
  ];

  const username = useMemo(() => getUsernameFromToken(token), [token]);

  if (!authReady) {
    return (
      <div className="app">
        <div className="empty">Initialisation…</div>
      </div>
    );
  }

  if (authConfig?.enabled && !token) {
    return (
      <div className="app" style={{ maxWidth: 460, paddingTop: 64 }}>
        {toast && <div className={`toast ${toast.isError ? 'error' : ''}`}>{toast.text}</div>}
        <div className="panel" style={{ textAlign: 'center', padding: 32 }}>
          <img src="/icon.svg" alt="Katalog" width={56} height={56} style={{ marginBottom: 12 }} />
          <h1 style={{ margin: '0 0 8px' }}>Katalog</h1>
          <p className="card-sub" style={{ whiteSpace: 'normal', marginBottom: 24 }}>
            {authError
              ? `Connexion SSO interrompue : ${authError}`
              : 'Connecte-toi avec ton compte SSO pour accéder à ta bibliothèque (livres, BD, comics, CD, vinyles).'}
          </p>
          <button className="btn btn-primary" style={{ width: '100%' }} onClick={() => startLogin(authConfig)}>
            <LogIn size={18} />
            Se connecter avec le SSO
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="app">
      {toast && <div className={`toast ${toast.isError ? 'error' : ''}`}>{toast.text}</div>}

      <header className="header">
        <div className="brand">
          <img src="/icon.svg" alt="Katalog" width={36} height={36} />
          <div>
            <h1>Katalog</h1>
            <span>
              Fuzzy Forge · {catalog.length} fiches{username ? ` · ${username}` : ''}
            </span>
          </div>
        </div>
        <div className="row" style={{ gap: 8 }}>
          <nav className="nav-desktop">
            {navItems.map(({ id, label, icon: Icon }) => (
              <button
                key={id}
                className={`nav-btn ${tab === id ? 'active' : ''}`}
                onClick={() => setTab(id)}
              >
                <Icon size={16} />
                {label}
              </button>
            ))}
          </nav>
          <button
            className="btn avatar-btn"
            onClick={() => setProfileOpen(true)}
            title={username ? `Profil (${username})` : 'Profil & préférences'}
            aria-label="Profil et préférences"
          >
            {username ? username.charAt(0).toUpperCase() : <User size={18} />}
          </button>
        </div>
      </header>

      {tab === 'library' && (
        <>
          {library.length > 0 && (
            <div className="stats-strip">
              <div className="stat-card">
                <span className="stat-label">Collection</span>
                <span className="stat-value sky">{stats.total}</span>
              </div>
              <div className="stat-card">
                <span className="stat-label">Terminés</span>
                <span className="stat-value violet">{stats.finished}</span>
              </div>
              <div className="stat-card">
                <span className="stat-label">En cours</span>
                <span className="stat-value">{stats.inProgress}</span>
              </div>
              {stats.loaned > 0 && (
                <div className="stat-card">
                  <span className="stat-label">Prêtés</span>
                  <span className="stat-value amber">
                    <HandHeart size={16} />
                    {stats.loaned}
                  </span>
                </div>
              )}
              <div className="stat-card">
                <span className="stat-label">Note moy.</span>
                <span className="stat-value amber">
                  {stats.avgRating ? (
                    <>
                      <Star size={16} fill="var(--accent)" color="var(--accent)" />
                      {stats.avgRating}
                    </>
                  ) : (
                    '—'
                  )}
                </span>
              </div>
            </div>
          )}

          <div className="toolbar">
            <div className="search-row">
              <div className="search-box">
                <Search size={18} color="var(--muted)" />
                <input
                  placeholder="Rechercher un titre, auteur, artiste, éditeur, code-barres…"
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                />
                {query && (
                  <button
                    type="button"
                    className="search-clear"
                    onClick={() => setQuery('')}
                    aria-label="Effacer la recherche"
                  >
                    <X size={16} />
                  </button>
                )}
              </div>
              {existingLocations.length > 0 && (
                <select
                  className="select"
                  value={locationFilter}
                  onChange={(e) => setLocationFilter(e.target.value)}
                  aria-label="Filtrer par emplacement"
                >
                  <option value="ALL">Tous emplacements</option>
                  {existingLocations.map((loc) => (
                    <option key={loc} value={loc}>
                      📍 {loc}
                    </option>
                  ))}
                </select>
              )}
              <select
                className="select"
                value={sortBy}
                onChange={(e) => setSortBy(e.target.value as SortKey)}
                aria-label="Trier par"
              >
                <option value="recent">Récents</option>
                <option value="title">Titre A→Z</option>
                <option value="author">Auteur A→Z</option>
                <option value="rating">Mieux notés</option>
              </select>
              {library.length > 0 && (
                <button
                  type="button"
                  className="btn btn-sky"
                  onClick={() => setSurpriseOpen(true)}
                  title="Tirer au sort un titre à lire ou écouter ce soir"
                >
                  <Dices size={16} />
                  Surprends-moi
                </button>
              )}
            </div>
            <div className="chips">
              <button
                type="button"
                className={`chip ${libraryView === 'grid' ? 'active' : ''}`}
                onClick={() => setLibraryView('grid')}
              >
                <LayoutGrid size={12} style={{ marginRight: 5, verticalAlign: '-1px' }} />
                Grille
              </button>
              <button
                type="button"
                className={`chip ${libraryView === 'series' ? 'active' : ''}`}
                onClick={() => setLibraryView('series')}
              >
                <Layers size={12} style={{ marginRight: 5, verticalAlign: '-1px' }} />
                Séries{existingSeries.length > 0 ? ` (${existingSeries.length})` : ''}
              </button>
              <span className="chip-divider" />
              <button
                className={`chip ${typeFilter === 'ALL' ? 'active' : ''}`}
                onClick={() => setTypeFilter('ALL')}
              >
                Tous
              </button>
              {MEDIA_TYPES.map((t) => (
                <button
                  key={t}
                  className={`chip ${typeFilter === t ? 'active' : ''}`}
                  onClick={() => setTypeFilter(t)}
                >
                  {MEDIA_LABELS[t]}
                </button>
              ))}
              <span className="chip-divider" />
              {(['ALL', 'TO_READ', 'READING', 'READ'] as const).map((s) => (
                <button
                  key={s}
                  className={`chip ${statusFilter === s ? 'active' : ''}`}
                  onClick={() => setStatusFilter(s)}
                >
                  {s === 'ALL' ? 'Tous statuts' : STATUS_LABELS[s]}
                </button>
              ))}
              {stats.loaned > 0 && (
                <>
                  <span className="chip-divider" />
                  <button
                    className={`chip ${loanedOnly ? 'active' : ''}`}
                    onClick={() => setLoanedOnly((v) => !v)}
                  >
                    <HandHeart size={12} style={{ marginRight: 5, verticalAlign: '-1px' }} />
                    Prêtés ({stats.loaned})
                  </button>
                </>
              )}
            </div>
            <div className="chips">
              <span className="card-sub" style={{ fontSize: '0.78rem', display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <FolderHeart size={13} color="var(--accent-violet)" />
                Ambiances :
              </span>
              <button
                type="button"
                className={`chip ${collectionFilter === 'ALL' ? 'active' : ''}`}
                onClick={() => setCollectionFilter('ALL')}
              >
                Toutes
              </button>
              {collections.map((col) => (
                <button
                  key={col.id}
                  type="button"
                  className={`chip ${collectionFilter === col.id ? 'active' : ''}`}
                  onClick={() => setCollectionFilter(collectionFilter === col.id ? 'ALL' : col.id)}
                >
                  {col.name} ({col.bookIds.length})
                </button>
              ))}
              {newCollectionOpen ? (
                <form className="row" style={{ gap: 6 }} onSubmit={handleCreateCollection}>
                  <input
                    className="input"
                    style={{ padding: '5px 10px', fontSize: '0.8rem', width: 190 }}
                    placeholder="Ex. Soirée Doom & Sci-Fi"
                    value={newCollectionName}
                    onChange={(e) => setNewCollectionName(e.target.value)}
                    autoFocus
                  />
                  <button type="submit" className="btn btn-primary" style={{ padding: '5px 10px', fontSize: '0.8rem' }}>
                    Créer
                  </button>
                  <button
                    type="button"
                    className="btn"
                    style={{ padding: '5px 8px' }}
                    onClick={() => setNewCollectionOpen(false)}
                  >
                    <X size={13} />
                  </button>
                </form>
              ) : (
                <button
                  type="button"
                  className="chip"
                  onClick={() => setNewCollectionOpen(true)}
                >
                  + Ambiance
                </button>
              )}
            </div>
          </div>

          {loading ? (
            <div className="empty">Chargement…</div>
          ) : libraryView === 'series' ? (
            <SeriesView
              library={library}
              onSelectEntry={(entry) => setSelected(entry)}
              onSearchMissing={(seriesName, volNum, type) => {
                setPendingSearch({ q: `${seriesName} ${volNum}`, type });
                setAddMode('search');
                setTab('scanner');
              }}
            />
          ) : filteredLibrary.length === 0 ? (
            <div className="empty">
              <p>Aucun élément dans ta bibliothèque pour ce filtre.</p>
              <button className="btn btn-primary" onClick={() => setTab('scanner')}>
                <Plus size={16} />
                Scanner ou ajouter un média
              </button>
            </div>
          ) : (
            <div
              className="grid"
              style={
                preferences.compactGrid
                  ? { gridTemplateColumns: 'repeat(auto-fill, minmax(135px, 1fr))', gap: 12 }
                  : undefined
              }
            >
              {filteredLibrary.map((entry) => {
                const { media, userMedia } = entry;
                const isMusic = media.type === 'CD' || media.type === 'VINYL';
                const loanDays = userMedia.loanedAt
                  ? Math.max(0, Math.floor((Date.now() - new Date(userMedia.loanedAt).getTime()) / 86400000))
                  : null;
                const loanOverdue = loanDays !== null && loanDays >= 30;
                return (
                  <article key={userMedia.id} className="card" onClick={() => setSelected(entry)}>
                    <div className={`cover ${isMusic ? 'square' : ''}`}>
                      <MediaCover coverUrl={media.coverUrl} title={media.title} type={media.type} showFallbackTitle />
                      <span className="badge-type" data-type={media.type}>{MEDIA_LABELS[media.type] ?? media.type}</span>
                      {userMedia.loanedTo && (
                        <span className={`badge-loan ${loanOverdue ? 'overdue' : ''}`}>
                          <HandHeart size={11} />
                          {userMedia.loanedTo}
                          {loanDays !== null ? ` · ${loanDays}j` : ''}
                        </span>
                      )}
                    </div>
                    <div className="card-body">
                      <div className="card-title">{media.title}</div>
                      <div className="card-sub">{media.author}</div>
                      {userMedia.location && (
                        <div className="card-location">
                          <MapPin size={11} />
                          <span>{userMedia.location}</span>
                        </div>
                      )}
                      <div className="card-meta">
                        <span>
                          {STATUS_LABELS[userMedia.status]}
                          {preferences.showSourceBadge && media.source
                            ? ` · ${SOURCE_LABELS[media.source] ?? media.source}`
                            : ''}
                        </span>
                        {userMedia.rating ? (
                          <span className="stars">
                            <Star size={12} fill="var(--accent)" />
                            {userMedia.rating}
                          </span>
                        ) : null}
                      </div>
                    </div>
                  </article>
                );
              })}
            </div>
          )}
        </>
      )}

      {tab === 'scanner' && (
        <div>
          <div className="mode-switch" role="tablist" aria-label="Mode d'ajout">
            <button
              type="button"
              role="tab"
              aria-selected={addMode === 'search'}
              className={`mode-switch-btn ${addMode === 'search' ? 'active' : ''}`}
              onClick={() => setAddMode('search')}
            >
              <Search size={16} />
              Rechercher & Explorer
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={addMode === 'scan'}
              className={`mode-switch-btn ${addMode === 'scan' ? 'active' : ''}`}
              onClick={() => setAddMode('scan')}
            >
              <ScanBarcode size={16} />
              Scanner / Saisie manuelle
            </button>
          </div>

          {addMode === 'search' ? (
            <SearchView
              libraryIsbns={libraryIsbns}
              wishlistIsbns={wishlistIsbns}
              initialQuery={pendingSearch}
              onInitialQueryConsumed={() => setPendingSearch(null)}
              onAdded={async (msg) => {
                notify(msg);
                await refresh();
              }}
              onError={(msg) => notify(msg, true)}
            />
          ) : (
            <Suspense fallback={<div className="empty">Chargement du scanner…</div>}>
              <ScannerView
                defaultType={preferences.defaultScannerType}
                onAdded={async (msg) => {
                  notify(msg);
                  await refresh();
                }}
                onError={(msg) => notify(msg, true)}
              />
            </Suspense>
          )}
        </div>
      )}

      {tab === 'wishlist' && (
        <div>
          <div className="row" style={{ justifyContent: 'space-between', marginBottom: 16 }}>
            <div>
              <h2 style={{ margin: '0 0 2px', fontSize: '1.1rem' }}>Ma Wishlist ({wishlist.length})</h2>
              <span className="card-sub">Partage ta liste avec tes proches en mode Anti-Spoiler</span>
            </div>
            <button type="button" className="btn btn-primary" onClick={() => setShareOpen(true)}>
              <Gift size={16} />
              Partager ma wishlist
            </button>
          </div>
          {wishlist.length === 0 ? (
            <div className="empty">Ta wishlist est vide.</div>
          ) : (
            <div className="grid">
              {wishlist.map((entry) => {
                const { media } = entry;
                const isMusic = media.type === 'CD' || media.type === 'VINYL';
                return (
                  <article key={entry.wishlist.id} className="card" style={{ cursor: 'default' }}>
                    <div className={`cover ${isMusic ? 'square' : ''}`}>
                      <MediaCover coverUrl={media.coverUrl} title={media.title} type={media.type} showFallbackTitle />
                      <span className="badge-type" data-type={media.type}>{MEDIA_LABELS[media.type] ?? media.type}</span>
                    </div>
                    <div className="card-body">
                      <div className="card-title">{media.title}</div>
                      <div className="card-sub">{media.author}</div>
                      <div className="row" style={{ marginTop: 10 }}>
                        <button
                          className="btn btn-primary"
                          style={{ flex: 1, padding: '6px 8px', fontSize: '0.8rem' }}
                          onClick={() => moveWishlistToLibrary(entry)}
                        >
                          <Plus size={14} />
                          Acquis
                        </button>
                        <button
                          className="btn btn-danger"
                          style={{ padding: '6px 8px' }}
                          onClick={() => removeWishlist(entry)}
                          aria-label="Supprimer"
                        >
                          <Trash2 size={14} />
                        </button>
                      </div>
                    </div>
                  </article>
                );
              })}
            </div>
          )}
        </div>
      )}

      {profileOpen && (
        <ProfileModal
          username={username}
          authConfig={authConfig}
          isAuthenticated={Boolean(token)}
          preferences={preferences}
          onChangePreferences={(next) => {
            setPreferences(next);
            savePreferences(next);
          }}
          onSetupPasskey={() => authConfig && startPasskeySetup(authConfig)}
          onNotify={notify}
          onLogin={() => authConfig && startLogin(authConfig)}
          onLogout={() => authConfig && logout(authConfig)}
          onClose={() => setProfileOpen(false)}
        />
      )}

      {selected && (
        <DetailModal
          key={selected.userMedia.id}
          entry={selected}
          library={library}
          collections={collections}
          existingLocations={existingLocations}
          existingSeries={existingSeries}
          onClose={() => setSelected(null)}
          onSelectEntry={(next) => setSelected(next)}
          onToggleCollection={handleToggleCollection}
          onUpdated={(msg) => {
            notify(msg ?? 'Fiche mise à jour');
            refresh();
          }}
          onError={(msg) => notify(msg, true)}
        />
      )}

      {shareOpen && (
        <ShareWishlistModal
          defaultName={username}
          onClose={() => setShareOpen(false)}
          onNotify={notify}
        />
      )}

      {surpriseOpen && (
        <SurpriseModal
          library={library}
          onClose={() => setSurpriseOpen(false)}
          onOpenDetail={(entry) => setSelected(entry)}
          onStarted={async (msg) => {
            notify(msg);
            await refresh();
          }}
          onError={(msg) => notify(msg, true)}
        />
      )}

      <nav className="nav-mobile">
        {navItems.map(({ id, label, icon: Icon }) => (
          <button
            key={id}
            className={`nav-btn ${tab === id ? 'active' : ''}`}
            onClick={() => setTab(id)}
          >
            <Icon size={20} />
            {label.split(' (')[0]}
          </button>
        ))}
      </nav>
    </div>
  );
}
