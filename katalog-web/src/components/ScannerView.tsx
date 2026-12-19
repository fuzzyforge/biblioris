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
import { Html5Qrcode, Html5QrcodeSupportedFormats } from 'html5-qrcode';
import {
  Camera,
  CameraOff,
  CheckCircle2,
  HandHeart,
  Heart,
  Loader2,
  MapPin,
  PenLine,
  Plus,
  Search,
  ShoppingBag,
  Sparkles,
  Users,
} from 'lucide-react';
import { api } from '../api';
import {
  MEDIA_LABELS,
  SOURCE_LABELS,
  type BarcodeCheckResult,
  type MediaItem,
  type MediaType,
} from '../types';
import { MediaCover } from './MediaCover';

interface ScannerViewProps {
  defaultType?: MediaType | '';
  onAdded: (message: string) => void;
  onError: (message: string) => void;
}

const TYPES: MediaType[] = ['BOOK', 'BD', 'COMICS', 'CD', 'VINYL'];

export function ScannerView({ defaultType = '', onAdded, onError }: ScannerViewProps) {
  const [barcode, setBarcode] = useState('');
  const [selectedType, setSelectedType] = useState<MediaType | ''>(defaultType);
  const [scanning, setScanning] = useState(false);
  const [loading, setLoading] = useState(false);
  const [shopMode, setShopMode] = useState(false);
  const [shopResult, setShopResult] = useState<BarcodeCheckResult | null>(null);
  const [found, setFound] = useState<MediaItem | null>(null);
  const [notFound, setNotFound] = useState(false);
  const [showManual, setShowManual] = useState(false);

  // Formulaire manuel
  const [manualTitle, setManualTitle] = useState('');
  const [manualAuthor, setManualAuthor] = useState('');
  const [manualPublisher, setManualPublisher] = useState('');
  const [manualYear, setManualYear] = useState('');
  const [manualSeries, setManualSeries] = useState('');
  const [manualVolume, setManualVolume] = useState('');
  const [manualType, setManualType] = useState<MediaType>('BOOK');

  const scannerRef = useRef<Html5Qrcode | null>(null);

  useEffect(() => {
    return () => {
      if (scannerRef.current?.isScanning) {
        scannerRef.current.stop().catch(() => {});
      }
    };
  }, []);

  const stopCamera = async () => {
    if (scannerRef.current?.isScanning) {
      await scannerRef.current.stop().catch(() => {});
    }
    setScanning(false);
  };

  const startCamera = async () => {
    setScanning(true);
    try {
      const qr = new Html5Qrcode('katalog-scanner', {
        formatsToSupport: [
          Html5QrcodeSupportedFormats.EAN_13,
          Html5QrcodeSupportedFormats.EAN_8,
          Html5QrcodeSupportedFormats.UPC_A,
          Html5QrcodeSupportedFormats.UPC_E,
        ],
        verbose: false,
      });
      scannerRef.current = qr;
      await qr.start(
        { facingMode: 'environment' },
        { fps: 10, qrbox: { width: 260, height: 140 } },
        async (decodedText) => {
          setBarcode(decodedText);
          await stopCamera();
          await runLookup(decodedText, selectedType || undefined);
        },
        () => {}
      );
    } catch (err) {
      setScanning(false);
      onError(err instanceof Error ? err.message : 'Impossible d’accéder à la caméra');
    }
  };

  const runLookup = async (code: string, type?: MediaType) => {
    const clean = code.replace(/[\s-]+/g, '').trim();
    if (!clean) return;
    setLoading(true);
    setFound(null);
    setShopResult(null);
    setNotFound(false);
    try {
      if (shopMode) {
        const res = await api.checkBarcode(clean, type);
        setShopResult(res);
        setShowManual(false);
        return;
      }
      const item = await api.lookupBarcode(clean, type);
      if (item) {
        setFound(item);
        setShowManual(false);
      } else {
        setNotFound(true);
        setShowManual(true);
        setManualType(type ?? (clean.startsWith('978') || clean.startsWith('979') ? 'BOOK' : 'CD'));
      }
    } catch (err) {
      onError(err instanceof Error ? err.message : 'Erreur lors de la recherche');
    } finally {
      setLoading(false);
    }
  };

  const handleBuyFromWishlist = async (result: BarcodeCheckResult) => {
    if (!result.media || !result.wishlistId) return;
    setLoading(true);
    try {
      await api.addToLibrary(result.media.id);
      await api.removeFromWishlist(result.wishlistId);
      onAdded(`« ${result.media.title} » acheté et déplacé dans ta bibliothèque !`);
      setShopResult({ ...result, status: 'IN_LIBRARY', wishlistId: null });
    } catch (err) {
      onError(err instanceof Error ? err.message : 'Erreur lors du transfert');
    } finally {
      setLoading(false);
    }
  };

  const handleSaveItemTo = async (item: MediaItem, destination: 'library' | 'wishlist') => {
    setLoading(true);
    try {
      let catalogItem: MediaItem;
      if (item.id) {
        catalogItem = item;
      } else {
        try {
          catalogItem = await api.addByBarcode(item.isbn, item.type);
        } catch {
          const all = await api.getCatalog();
          const existing = all.find((b) => b.isbn === item.isbn);
          if (!existing) throw new Error('Impossible d’enregistrer la fiche');
          catalogItem = existing;
        }
      }
      if (destination === 'library') {
        await api.addToLibrary(catalogItem.id);
        onAdded(`« ${catalogItem.title} » ajouté à ta bibliothèque`);
        if (shopMode && shopResult) {
          setShopResult({ ...shopResult, status: 'IN_LIBRARY', media: catalogItem });
        }
      } else {
        await api.addToWishlist(catalogItem.id);
        onAdded(`« ${catalogItem.title} » ajouté à ta wishlist`);
        if (shopMode && shopResult) {
          setShopResult({ ...shopResult, status: 'IN_WISHLIST', media: catalogItem });
        }
      }
      if (!shopMode) {
        setFound(null);
        setBarcode('');
      }
    } catch (err) {
      onError(err instanceof Error ? err.message : 'Erreur lors de l’ajout');
    } finally {
      setLoading(false);
    }
  };

  const handleSaveToLibrary = async () => {
    if (!found) return;
    setLoading(true);
    try {
      let catalogItem: MediaItem;
      try {
        catalogItem = await api.addByBarcode(found.isbn, found.type);
      } catch {
        const all = await api.getCatalog();
        const existing = all.find((b) => b.isbn === found.isbn);
        if (!existing) throw new Error('Impossible d’enregistrer la fiche');
        catalogItem = existing;
      }
      await api.addToLibrary(catalogItem.id);
      onAdded(`« ${catalogItem.title} » ajouté à ta bibliothèque`);
      setFound(null);
      setBarcode('');
    } catch (err) {
      onError(err instanceof Error ? err.message : 'Erreur lors de l’ajout');
    } finally {
      setLoading(false);
    }
  };

  const handleSaveToWishlist = async () => {
    if (!found) return;
    setLoading(true);
    try {
      let catalogItem: MediaItem;
      try {
        catalogItem = await api.addByBarcode(found.isbn, found.type);
      } catch {
        const all = await api.getCatalog();
        const existing = all.find((b) => b.isbn === found.isbn);
        if (!existing) throw new Error('Impossible d’enregistrer la fiche');
        catalogItem = existing;
      }
      await api.addToWishlist(catalogItem.id);
      onAdded(`« ${catalogItem.title} » ajouté à ta wishlist`);
      setFound(null);
      setBarcode('');
    } catch (err) {
      onError(err instanceof Error ? err.message : 'Erreur lors de l’ajout à la wishlist');
    } finally {
      setLoading(false);
    }
  };

  const handleCreateManual = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!manualTitle.trim()) return;
    setLoading(true);
    try {
      const created = await api.createManual({
        isbn: barcode.trim() || `MANUAL-${Date.now()}`,
        title: manualTitle.trim(),
        author: manualAuthor.trim() || 'Inconnu',
        publisher: manualPublisher.trim() || null,
        coverUrl: null,
        type: manualType,
        publicationYear: manualYear ? parseInt(manualYear, 10) || 0 : 0,
        series: manualSeries.trim() || null,
        volume: manualVolume.trim() || null,
      });
      await api.addToLibrary(created.id);
      onAdded(`« ${created.title} » créé et ajouté à ta bibliothèque`);
      setNotFound(false);
      setShowManual(false);
      setBarcode('');
      setManualTitle('');
      setManualAuthor('');
      setManualPublisher('');
      setManualYear('');
      setManualSeries('');
      setManualVolume('');
    } catch (err) {
      onError(err instanceof Error ? err.message : 'Erreur lors de la création manuelle');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div>
      <div className="panel">
        <div className="row" style={{ justifyContent: 'space-between', marginBottom: 12 }}>
          <h2 style={{ margin: 0 }}>
            {shopMode
              ? 'Mode Magasin / Disquaire — Vérification instantanée'
              : 'Scanner ou saisir un code-barres (ISBN / EAN / UPC)'}
          </h2>
          <button
            type="button"
            className={`btn ${shopMode ? 'btn-shop-active' : ''}`}
            onClick={() => {
              setShopMode((v) => !v);
              setShopResult(null);
              setFound(null);
              setNotFound(false);
            }}
          >
            <ShoppingBag size={16} />
            {shopMode ? 'Mode Magasin actif' : 'Mode Magasin'}
          </button>
        </div>
        {shopMode && (
          <p className="card-sub" style={{ whiteSpace: 'normal', margin: '0 0 12px' }}>
            Scanne ou saisis un code-barres en librairie, chez ton disquaire ou en brocante pour savoir instantanément si tu l’as déjà, s’il est dans ta wishlist ou chez un autre membre.
          </p>
        )}
        <div className="row">
          <input
            className="input"
            style={{ flex: 1, minWidth: 200 }}
            placeholder="Ex. 9782205049657 (BD) ou 0888837168618 (Vinyle)"
            value={barcode}
            onChange={(e) => setBarcode(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') runLookup(barcode, selectedType || undefined);
            }}
          />
          <select
            className="select"
            value={selectedType}
            onChange={(e) => setSelectedType(e.target.value as MediaType | '')}
          >
            <option value="">Type : Auto</option>
            {TYPES.map((t) => (
              <option key={t} value={t}>
                {MEDIA_LABELS[t]}
              </option>
            ))}
          </select>
          <button
            className="btn btn-primary"
            disabled={loading || !barcode.trim()}
            onClick={() => runLookup(barcode, selectedType || undefined)}
          >
            <Search size={16} />
            Rechercher
          </button>
          {scanning ? (
            <button className="btn btn-danger" onClick={stopCamera}>
              <CameraOff size={16} />
              Arrêter
            </button>
          ) : (
            <button className="btn btn-sky" onClick={startCamera}>
              <Camera size={16} />
              Caméra
            </button>
          )}
          <button
            type="button"
            className={`btn ${showManual ? 'btn-sky' : ''}`}
            onClick={() => {
              setShowManual((v) => !v);
              setNotFound(false);
            }}
          >
            <PenLine size={16} />
            Ajout manuel
          </button>
        </div>

        {loading && (
          <div className="loading-banner">
            <Loader2 size={16} className="spin" />
            Recherche multi-sources (BnF, Open Library, Google Books, MusicBrainz…)
          </div>
        )}

        <div
          id="katalog-scanner"
          className="scanner-box"
          style={{ display: scanning ? 'block' : 'none' }}
        />

        {shopResult && (
          <div className={`shop-banner shop-${shopResult.status.toLowerCase()}`}>
            <div className="shop-banner-head">
              {shopResult.status === 'IN_LIBRARY' && (
                <>
                  <CheckCircle2 size={22} />
                  <span>Déjà dans ta bibliothèque !</span>
                </>
              )}
              {shopResult.status === 'IN_WISHLIST' && (
                <>
                  <Heart size={22} />
                  <span>Dans ta wishlist !</span>
                </>
              )}
              {shopResult.status === 'AVAILABLE' && (
                <>
                  <Sparkles size={22} />
                  <span>Pas encore dans ta collection</span>
                </>
              )}
              {shopResult.status === 'NOT_FOUND' && (
                <>
                  <Search size={22} />
                  <span>Code-barres inconnu ({shopResult.barcode})</span>
                </>
              )}
            </div>

            {shopResult.ownedByOthersCount > 0 && (
              <div className="shop-others-pill">
                <Users size={14} />
                Déjà dans la bibliothèque de {shopResult.ownedByOthersCount} autre
                {shopResult.ownedByOthersCount > 1 ? 's membres' : ' membre'} sur cette instance
              </div>
            )}

            {shopResult.media && (
              <div className="preview" style={{ marginTop: 12, paddingTop: 12 }}>
                <div
                  className="preview-cover"
                  style={{
                    aspectRatio:
                      shopResult.media.type === 'CD' || shopResult.media.type === 'VINYL' ? '1 / 1' : '3 / 4',
                  }}
                >
                  <MediaCover
                    coverUrl={shopResult.media.coverUrl}
                    title={shopResult.media.title}
                    type={shopResult.media.type}
                  />
                </div>
                <div className="preview-info">
                  <h3 style={{ margin: '0 0 4px' }}>{shopResult.media.title}</h3>
                  <p className="card-sub" style={{ margin: '0 0 6px' }}>
                    {shopResult.media.author}
                    {shopResult.media.publisher ? ` · ${shopResult.media.publisher}` : ''}
                    {shopResult.media.publicationYear ? ` (${shopResult.media.publicationYear})` : ''}
                  </p>

                  {shopResult.status === 'IN_LIBRARY' && shopResult.userBook && (
                    <div className="chips" style={{ marginBottom: 10 }}>
                      {shopResult.userBook.location && (
                        <span className="chip active">
                          <MapPin size={12} style={{ marginRight: 4, verticalAlign: '-1px' }} />
                          {shopResult.userBook.location}
                        </span>
                      )}
                      {shopResult.userBook.loanedTo && (
                        <span className="chip" style={{ borderColor: 'var(--accent)', color: 'var(--accent-hover)' }}>
                          <HandHeart size={12} style={{ marginRight: 4, verticalAlign: '-1px' }} />
                          Prêté à {shopResult.userBook.loanedTo}
                        </span>
                      )}
                      {shopResult.userBook.rating && (
                        <span className="chip">★ {shopResult.userBook.rating}/5</span>
                      )}
                    </div>
                  )}

                  <div className="row" style={{ marginTop: 10 }}>
                    {shopResult.status === 'IN_WISHLIST' && (
                      <button
                        type="button"
                        className="btn btn-primary"
                        disabled={loading}
                        onClick={() => handleBuyFromWishlist(shopResult)}
                      >
                        <Plus size={16} />
                        Je l’achète → Acquis
                      </button>
                    )}
                    {shopResult.status === 'AVAILABLE' && (
                      <>
                        <button
                          type="button"
                          className="btn btn-primary"
                          disabled={loading}
                          onClick={() => handleSaveItemTo(shopResult.media!, 'library')}
                        >
                          <Plus size={16} />
                          Ajouter à ma bibliothèque
                        </button>
                        <button
                          type="button"
                          className="btn"
                          disabled={loading}
                          onClick={() => handleSaveItemTo(shopResult.media!, 'wishlist')}
                        >
                          <Heart size={16} />
                          Wishlist
                        </button>
                      </>
                    )}
                  </div>
                </div>
              </div>
            )}

            {shopResult.status === 'NOT_FOUND' && (
              <div className="row" style={{ marginTop: 10 }}>
                <button
                  type="button"
                  className="btn btn-sky"
                  onClick={() => {
                    setShowManual(true);
                    setNotFound(true);
                  }}
                >
                  <PenLine size={15} />
                  Créer manuellement
                </button>
              </div>
            )}
          </div>
        )}

        {found && (
          <div className="preview">
            <div className="preview-cover" style={{ aspectRatio: found.type === 'CD' || found.type === 'VINYL' ? '1 / 1' : '3 / 4' }}>
              <MediaCover coverUrl={found.coverUrl} title={found.title} type={found.type} />
            </div>
            <div className="preview-info">
              <div className="row" style={{ marginBottom: 6 }}>
                <span className="chip active">{MEDIA_LABELS[found.type] ?? found.type}</span>
                {found.source && (
                  <span className="chip">Source : {SOURCE_LABELS[found.source] ?? found.source}</span>
                )}
              </div>
              <h3 style={{ margin: '4px 0' }}>{found.title}</h3>
              <p className="card-sub" style={{ margin: '0 0 6px' }}>
                {found.author}
                {found.publisher ? ` · ${found.publisher}` : ''}
                {found.publicationYear ? ` (${found.publicationYear})` : ''}
              </p>
              <p className="card-sub" style={{ margin: '0 0 14px' }}>
                Code-barres : {found.isbn}
              </p>
              <div className="row">
                <button className="btn btn-primary" disabled={loading} onClick={handleSaveToLibrary}>
                  <Plus size={16} />
                  Ajouter à ma bibliothèque
                </button>
                <button className="btn" disabled={loading} onClick={handleSaveToWishlist}>
                  <Heart size={16} />
                  Wishlist
                </button>
              </div>
            </div>
          </div>
        )}

        {showManual && (
          <form onSubmit={handleCreateManual} style={{ marginTop: 16, paddingTop: 16, borderTop: '1px solid var(--border)' }}>
            <p style={{ margin: '0 0 8px', color: 'var(--muted)', fontSize: '0.88rem' }}>
              {notFound
                ? 'Aucune fiche trouvée automatiquement (BnF, Open Library, Google Books, MusicBrainz, Discogs). Tu peux la créer manuellement :'
                : 'Créer une fiche manuellement (édition rare, fanzine, vinyle indépendant…) :'}
            </p>
            <div className="form-grid">
              <div className="field">
                <label>Titre *</label>
                <input className="input" required value={manualTitle} onChange={(e) => setManualTitle(e.target.value)} />
              </div>
              <div className="field">
                <label>Auteur / Artiste</label>
                <input className="input" value={manualAuthor} onChange={(e) => setManualAuthor(e.target.value)} />
              </div>
              <div className="field">
                <label>Éditeur / Label</label>
                <input className="input" value={manualPublisher} onChange={(e) => setManualPublisher(e.target.value)} />
              </div>
              <div className="field">
                <label>Type</label>
                <select className="select" value={manualType} onChange={(e) => setManualType(e.target.value as MediaType)}>
                  {TYPES.map((t) => (
                    <option key={t} value={t}>
                      {MEDIA_LABELS[t]}
                    </option>
                  ))}
                </select>
              </div>
              <div className="field">
                <label>Année</label>
                <input className="input" type="number" value={manualYear} onChange={(e) => setManualYear(e.target.value)} />
              </div>
              <div className="field">
                <label>Série</label>
                <input className="input" value={manualSeries} onChange={(e) => setManualSeries(e.target.value)} />
              </div>
              <div className="field">
                <label>Tome / Volume</label>
                <input className="input" value={manualVolume} onChange={(e) => setManualVolume(e.target.value)} />
              </div>
            </div>
            <div className="row" style={{ marginTop: 14 }}>
              <button type="submit" className="btn btn-primary" disabled={loading}>
                <Plus size={16} />
                Créer et ajouter à ma bibliothèque
              </button>
            </div>
          </form>
        )}
      </div>
    </div>
  );
}
