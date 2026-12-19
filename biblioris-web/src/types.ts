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
}

export interface UserMedia {
  id: string;
  bookId: string;
  status: ReadStatus;
  rating: number | null;
  review: string | null;
  addedAt: string;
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
  openlibrary: 'Open Library',
  'google-books': 'Google Books',
  musicbrainz: 'MusicBrainz',
  discogs: 'Discogs',
  manual: 'Manuel',
};
