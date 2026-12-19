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

export type MediaType = 'BOOK' | 'BD' | 'COMICS' | 'CD' | 'VINYL';

export type ReadStatus = 'TO_READ' | 'READING' | 'READ';

export interface MediaItem {
  id: string;
  isbn: string;
  title: string;
  author: string;
  publisher: string | null;
  coverUrl: string | null;
  type: MediaType;
  publicationYear: number;
  series: string | null;
  volume: string | null;
  source: string | null;
  summary?: string | null;
  tags?: string | null;
}

export interface UserMedia {
  id: string;
  bookId: string;
  status: ReadStatus;
  rating: number | null;
  review: string | null;
  location?: string | null;
  loanedTo?: string | null;
  loanedAt?: string | null;
  addedAt: string;
}

export type BarcodeCheckStatus = 'IN_LIBRARY' | 'IN_WISHLIST' | 'AVAILABLE' | 'NOT_FOUND';

export interface BarcodeCheckResult {
  barcode: string;
  status: BarcodeCheckStatus;
  media: MediaItem | null;
  userBook: UserMedia | null;
  wishlistId: string | null;
  ownedByOthersCount: number;
}

export interface MediaCollection {
  id: string;
  name: string;
  description: string | null;
  accentColor: string | null;
  bookIds: string[];
  createdAt: string;
}

export interface ShareLink {
  token: string;
  displayName: string | null;
  createdAt: string;
}

export interface PublicWishlistItem {
  wishlistId: string;
  media: MediaItem;
  reserved: boolean;
  reservedBy: string | null;
}

export interface PublicWishlistResponse {
  displayName: string | null;
  items: PublicWishlistItem[];
}

export interface SourceInfo {
  id: string;
  name: string;
  kind: string;
  custom: boolean;
  supportsLookup: boolean;
  supportsSearch: boolean;
}

export interface WishlistItem {
  id: string;
  bookId: string;
  addedAt: string;
}

export interface LibraryEntry {
  media: MediaItem;
  userMedia: UserMedia;
}

export interface WishlistEntry {
  media: MediaItem;
  wishlist: WishlistItem;
}

export const MEDIA_LABELS: Record<MediaType, string> = {
  BOOK: 'Livre',
  BD: 'BD',
  COMICS: 'Comics',
  CD: 'CD',
  VINYL: 'Vinyle',
};

export const STATUS_LABELS: Record<ReadStatus, string> = {
  TO_READ: 'À découvrir',
  READING: 'En cours',
  READ: 'Terminé',
};

export const SOURCE_LABELS: Record<string, string> = {
  bnf: 'BnF',
  itunes: 'Apple Books / iTunes',
  openlibrary: 'Open Library',
  'google-books': 'Google Books',
  musicbrainz: 'MusicBrainz',
  discogs: 'Discogs',
  manual: 'Manuel',
};
