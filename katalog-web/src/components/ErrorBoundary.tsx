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

import { Component, type ErrorInfo, type ReactNode } from 'react';

interface Props {
  children: ReactNode;
}

interface State {
  hasError: boolean;
  message: string;
}

export class ErrorBoundary extends Component<Props, State> {
  state: State = { hasError: false, message: '' };

  static getDerivedStateFromError(error: Error): State {
    return { hasError: true, message: error?.message || 'Erreur inattendue' };
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('Katalog UI error:', error, info);
  }

  render() {
    if (this.state.hasError) {
      return (
        <div className="app" style={{ maxWidth: 480, paddingTop: 64 }}>
          <div className="panel" style={{ textAlign: 'center', padding: 28 }}>
            <h2 style={{ margin: '0 0 8px' }}>Oups, quelque chose a coincé</h2>
            <p className="card-sub" style={{ whiteSpace: 'normal', marginBottom: 18 }}>
              {this.state.message}
            </p>
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => window.location.reload()}
            >
              Recharger Katalog
            </button>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}
