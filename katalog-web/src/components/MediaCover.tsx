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
import { BookOpen, Disc3 } from 'lucide-react';
import type { MediaType } from '../types';

interface MediaCoverProps {
  coverUrl?: string | null;
  title: string;
  type: MediaType;
  showFallbackTitle?: boolean;
}

export function MediaCover({ coverUrl, title, type, showFallbackTitle = false }: MediaCoverProps) {
  const [broken, setBroken] = useState(false);
  const isMusic = type === 'CD' || type === 'VINYL';
  const iconColor =
    type === 'CD' || type === 'VINYL'
      ? 'var(--accent-hover)'
      : type === 'COMICS'
        ? 'var(--accent-violet)'
        : 'var(--accent-sky)';

  if (coverUrl && !broken) {
    return <img src={coverUrl} alt={title} loading="lazy" onError={() => setBroken(true)} />;
  }

  return (
    <div className="cover-fallback">
      {isMusic ? <Disc3 size={42} color={iconColor} /> : <BookOpen size={42} color={iconColor} />}
      {showFallbackTitle && <span className="cover-fallback-title">{title}</span>}
    </div>
  );
}
