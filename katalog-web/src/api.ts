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

import { clearSession, getAccessToken } from './auth';
import type {
  BarcodeCheckResult,
  MediaCollection,
  MediaItem,
  MediaType,
  PublicWishlistResponse,
  ShareLink,
  SourceInfo,
  UserMedia,
  WishlistItem,
} from './types';

const API_BASE = import.meta.env.VITE_API_URL ?? '';

function authHeaders(extra?: Record<string, string>): Record<string, string> {
  const token = getAccessToken();
  return {
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...extra,
  };
}

async function handleJson<T>(res: Response): Promise<T> {
  if (res.status === 401) {
    clearSession();
    window.location.reload();
    throw new Error('Session expirée, reconnexion en cours…');
  }
  if (!res.ok) {
    let message = `Erreur HTTP ${res.status}`;
    try {
      const err = (await res.json()) as { error?: string };
      if (err.error) message = err.error;
    } catch {
      // ignore non-json error bodies
    }
    throw new Error(message);
  }
  return (await res.json()) as T;
}

export const api = {
  getCatalog: async (): Promise<MediaItem[]> => {
    const res = await fetch(`${API_BASE}/api/books`, { headers: authHeaders() });
    return handleJson<MediaItem[]>(res);
  },

  getSources: async (): Promise<SourceInfo[]> => {
    const res = await fetch(`${API_BASE}/api/sources`, { headers: authHeaders() });
    return handleJson<SourceInfo[]>(res);
  },

  searchCatalog: async (
    params: {
      q?: string;
      author?: string;
      year?: string;
      genre?: string;
      lang?: string;
      source?: string;
      type?: MediaType | '';
      limit?: number;
    },
    signal?: AbortSignal
  ): Promise<MediaItem[]> => {
    const qs = new URLSearchParams();
    if (params.q?.trim()) qs.set('q', params.q.trim());
    if (params.author?.trim()) qs.set('author', params.author.trim());
    if (params.year?.trim()) qs.set('year', params.year.trim());
    if (params.genre?.trim()) qs.set('genre', params.genre.trim());
    if (params.lang?.trim()) qs.set('lang', params.lang.trim());
    if (params.source?.trim()) qs.set('source', params.source.trim());
    if (params.type) qs.set('type', params.type);
    if (params.limit) qs.set('limit', String(params.limit));
    const res = await fetch(`${API_BASE}/api/books/search?${qs.toString()}`, {
      headers: authHeaders(),
      signal,
    });
    return handleJson<MediaItem[]>(res);
  },

  lookupBarcode: async (barcode: string, type?: MediaType): Promise<MediaItem | null> => {
    const clean = barcode.replace(/[\s-]+/g, '').trim();
    const qs = type ? `?type=${encodeURIComponent(type)}` : '';
    const res = await fetch(`${API_BASE}/api/books/lookup/${encodeURIComponent(clean)}${qs}`, {
      headers: authHeaders(),
    });
    if (res.status === 404) return null;
    return handleJson<MediaItem>(res);
  },

  checkBarcode: async (barcode: string, type?: MediaType): Promise<BarcodeCheckResult> => {
    const clean = barcode.replace(/[\s-]+/g, '').trim();
    const qs = type ? `?type=${encodeURIComponent(type)}` : '';
    const res = await fetch(`${API_BASE}/api/books/check/${encodeURIComponent(clean)}${qs}`, {
      headers: authHeaders(),
    });
    return handleJson<BarcodeCheckResult>(res);
  },

  addByBarcode: async (barcode: string, type?: MediaType): Promise<MediaItem> => {
    const clean = barcode.replace(/[\s-]+/g, '').trim();
    const qs = type ? `?type=${encodeURIComponent(type)}` : '';
    const res = await fetch(`${API_BASE}/api/books/add/${encodeURIComponent(clean)}${qs}`, {
      method: 'POST',
      headers: authHeaders(),
    });
    return handleJson<MediaItem>(res);
  },

  createManual: async (payload: Omit<MediaItem, 'id' | 'source'>): Promise<MediaItem> => {
    const res = await fetch(`${API_BASE}/api/books`, {
      method: 'POST',
      headers: authHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify({ ...payload, id: null, source: 'manual' }),
    });
    return handleJson<MediaItem>(res);
  },

  saveCatalogItem: async (payload: Omit<MediaItem, 'id'>): Promise<MediaItem> => {
    const res = await fetch(`${API_BASE}/api/books`, {
      method: 'POST',
      headers: authHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify({ ...payload, id: null }),
    });
    return handleJson<MediaItem>(res);
  },

  updateBookMetadata: async (id: string, payload: Partial<MediaItem>): Promise<MediaItem> => {
    const res = await fetch(`${API_BASE}/api/books/${encodeURIComponent(id)}`, {
      method: 'PUT',
      headers: authHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify(payload),
    });
    return handleJson<MediaItem>(res);
  },

  getUserLibrary: async (): Promise<UserMedia[]> => {
    const res = await fetch(`${API_BASE}/api/user-books`, { headers: authHeaders() });
    return handleJson<UserMedia[]>(res);
  },

  addToLibrary: async (bookId: string): Promise<UserMedia> => {
    const res = await fetch(`${API_BASE}/api/user-books/${encodeURIComponent(bookId)}`, {
      method: 'POST',
      headers: authHeaders(),
    });
    return handleJson<UserMedia>(res);
  },

  updateLibraryEntry: async (id: string, data: Partial<UserMedia>): Promise<UserMedia> => {
    const res = await fetch(`${API_BASE}/api/user-books/${encodeURIComponent(id)}`, {
      method: 'PUT',
      headers: authHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify(data),
    });
    return handleJson<UserMedia>(res);
  },

  removeFromLibrary: async (id: string): Promise<void> => {
    const res = await fetch(`${API_BASE}/api/user-books/${encodeURIComponent(id)}`, {
      method: 'DELETE',
      headers: authHeaders(),
    });
    if (!res.ok && res.status !== 204) {
      throw new Error(`Erreur HTTP ${res.status}`);
    }
  },

  getWishlist: async (): Promise<WishlistItem[]> => {
    const res = await fetch(`${API_BASE}/api/wishlist`, { headers: authHeaders() });
    return handleJson<WishlistItem[]>(res);
  },

  addToWishlist: async (bookId: string): Promise<WishlistItem> => {
    const res = await fetch(`${API_BASE}/api/wishlist/${encodeURIComponent(bookId)}`, {
      method: 'POST',
      headers: authHeaders(),
    });
    return handleJson<WishlistItem>(res);
  },

  removeFromWishlist: async (id: string): Promise<void> => {
    const res = await fetch(`${API_BASE}/api/wishlist/${encodeURIComponent(id)}`, {
      method: 'DELETE',
      headers: authHeaders(),
    });
    if (!res.ok && res.status !== 204) {
      throw new Error(`Erreur HTTP ${res.status}`);
    }
  },

  // === Collections / Ambiances Cross-Média ===
  getCollections: async (): Promise<MediaCollection[]> => {
    const res = await fetch(`${API_BASE}/api/collections`, { headers: authHeaders() });
    return handleJson<MediaCollection[]>(res);
  },

  createCollection: async (payload: {
    name: string;
    description?: string;
    accentColor?: string;
  }): Promise<MediaCollection> => {
    const res = await fetch(`${API_BASE}/api/collections`, {
      method: 'POST',
      headers: authHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify(payload),
    });
    return handleJson<MediaCollection>(res);
  },

  deleteCollection: async (id: string): Promise<void> => {
    const res = await fetch(`${API_BASE}/api/collections/${encodeURIComponent(id)}`, {
      method: 'DELETE',
      headers: authHeaders(),
    });
    if (!res.ok && res.status !== 204) {
      throw new Error(`Erreur HTTP ${res.status}`);
    }
  },

  addToCollection: async (collectionId: string, bookId: string): Promise<void> => {
    const res = await fetch(
      `${API_BASE}/api/collections/${encodeURIComponent(collectionId)}/items/${encodeURIComponent(bookId)}`,
      { method: 'POST', headers: authHeaders() }
    );
    if (!res.ok && res.status !== 204) {
      throw new Error(`Erreur HTTP ${res.status}`);
    }
  },

  removeFromCollection: async (collectionId: string, bookId: string): Promise<void> => {
    const res = await fetch(
      `${API_BASE}/api/collections/${encodeURIComponent(collectionId)}/items/${encodeURIComponent(bookId)}`,
      { method: 'DELETE', headers: authHeaders() }
    );
    if (!res.ok && res.status !== 204) {
      throw new Error(`Erreur HTTP ${res.status}`);
    }
  },

  // === Wishlist partageable Anti-Spoiler ===
  getWishlistShare: async (): Promise<ShareLink | null> => {
    const res = await fetch(`${API_BASE}/api/shares/wishlist`, { headers: authHeaders() });
    if (res.status === 404) return null;
    return handleJson<ShareLink>(res);
  },

  createWishlistShare: async (displayName?: string): Promise<ShareLink> => {
    const res = await fetch(`${API_BASE}/api/shares/wishlist`, {
      method: 'POST',
      headers: authHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify({ displayName: displayName?.trim() || null }),
    });
    return handleJson<ShareLink>(res);
  },

  revokeWishlistShare: async (): Promise<void> => {
    const res = await fetch(`${API_BASE}/api/shares/wishlist`, {
      method: 'DELETE',
      headers: authHeaders(),
    });
    if (!res.ok && res.status !== 204) {
      throw new Error(`Erreur HTTP ${res.status}`);
    }
  },

  getPublicWishlist: async (token: string): Promise<PublicWishlistResponse> => {
    const res = await fetch(`${API_BASE}/api/public/wishlist/${encodeURIComponent(token)}`);
    if (!res.ok) {
      throw new Error(res.status === 404 ? 'Ce lien de partage est introuvable ou a été révoqué.' : `Erreur HTTP ${res.status}`);
    }
    return (await res.json()) as PublicWishlistResponse;
  },

  reservePublicWishlistItem: async (token: string, wishlistId: string, reservedBy?: string): Promise<void> => {
    const res = await fetch(
      `${API_BASE}/api/public/wishlist/${encodeURIComponent(token)}/reserve/${encodeURIComponent(wishlistId)}`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ reservedBy: reservedBy?.trim() || null }),
      }
    );
    if (!res.ok) {
      let msg = `Erreur HTTP ${res.status}`;
      try {
        const err = (await res.json()) as { error?: string };
        if (err.error) msg = err.error;
      } catch {
        // ignore
      }
      throw new Error(msg);
    }
  },

  unreservePublicWishlistItem: async (token: string, wishlistId: string): Promise<void> => {
    const res = await fetch(
      `${API_BASE}/api/public/wishlist/${encodeURIComponent(token)}/reserve/${encodeURIComponent(wishlistId)}`,
      { method: 'DELETE' }
    );
    if (!res.ok && res.status !== 204) {
      throw new Error(`Erreur HTTP ${res.status}`);
    }
  },
};
