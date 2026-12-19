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

package io.fuzzyforge.biblioris.service;

import io.fuzzyforge.biblioris.configuration.BibliorisConfiguration;
import io.fuzzyforge.biblioris.lookup.MediaLookupRouteBuilder;
import io.fuzzyforge.biblioris.lookup.MediaParsers;
import io.fuzzyforge.biblioris.model.Book;
import io.fuzzyforge.biblioris.model.MediaType;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.lifecycle.Destroy;
import io.yupiik.fusion.json.JsonMapper;
import org.apache.camel.CamelContext;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.impl.DefaultCamelContext;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

@ApplicationScoped
public class BookLookupService {

    private static final Logger log = Logger.getLogger(BookLookupService.class.getName());

    private final CamelContext camelContext;
    private final ProducerTemplate producerTemplate;

    public BookLookupService(final JsonMapper jsonMapper, final BibliorisConfiguration config) {
        this.camelContext = new DefaultCamelContext();
        try {
            this.camelContext.addRoutes(new MediaLookupRouteBuilder(config, jsonMapper));
            this.camelContext.start();
            this.producerTemplate = this.camelContext.createProducerTemplate();
        } catch (final Exception e) {
            throw new IllegalStateException("Impossible de démarrer le contexte Apache Camel de lookup", e);
        }
    }

    public Optional<Book> lookupByIsbn(final String isbn) {
        return lookupByBarcode(isbn, null);
    }

    public Optional<Book> lookupByBarcode(final String barcode, final MediaType requestedType) {
        final var normalized = MediaParsers.normalizeBarcode(barcode);
        if (normalized.isBlank()) {
            return Optional.empty();
        }
        log.info("Camel lookup barcode=" + normalized + ", type=" + requestedType);
        final Map<String, Object> headers = new HashMap<>();
        if (requestedType != null) {
            headers.put(MediaLookupRouteBuilder.HEADER_MEDIA_TYPE, requestedType);
        }
        final Book result = producerTemplate.requestBodyAndHeaders(
                MediaLookupRouteBuilder.DIRECT_LOOKUP_BARCODE, normalized, headers, Book.class);
        return Optional.ofNullable(result);
    }

    @Destroy
    public void stop() {
        try {
            producerTemplate.stop();
        } catch (final Exception ignored) {
            // best effort
        }
        try {
            camelContext.stop();
        } catch (final Exception ignored) {
            // best effort
        }
    }
}
