package me.dgst.qrreport.search;

import java.io.Closeable;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.LongPoint;
import org.apache.lucene.document.NumericDocValuesField;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.PrefixQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.SearcherFactory;
import org.apache.lucene.search.SearcherManager;
import org.apache.lucene.search.Sort;
import org.apache.lucene.search.SortField;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopFieldDocs;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;

public final class ReportLuceneIndex implements Closeable {

    private static final Sort CREATED_AT_DESC = new Sort(new SortField("createdAt", SortField.Type.LONG, true));

    private final Directory directory;
    private final Analyzer indexAnalyzer;
    private final Analyzer queryAnalyzer;
    private final IndexWriter writer;
    private final SearcherManager searcherManager;

    public static ReportLuceneIndex inMemory() {
        try {
            return new ReportLuceneIndex(new ByteBuffersDirectory());
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public ReportLuceneIndex(Directory directory) throws IOException {
        this.directory = directory;
        this.indexAnalyzer = NoriAnalyzers.indexAnalyzer();
        this.queryAnalyzer = NoriAnalyzers.korean();
        this.writer = new IndexWriter(directory, new IndexWriterConfig(indexAnalyzer));
        this.searcherManager = new SearcherManager(writer, new SearcherFactory());
    }

    public void upsert(IndexedReport report) {
        try {
            writer.updateDocument(new Term("id", report.id().toString()), toDocument(report));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public void deleteAll() {
        try {
            writer.deleteAll();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public void commit() {
        try {
            writer.commit();
            searcherManager.maybeRefreshBlocking();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public List<IndexedReport> search(String query, UUID organizationId) {
        return search(query, organizationId, false, 0, 50).reports();
    }

    public ReportSearchHits search(String query, UUID organizationId, boolean activeOnly, int page, int size) {
        IndexSearcher searcher = null;
        try {
            searcherManager.maybeRefresh();
            searcher = searcherManager.acquire();
            if (searcher.getIndexReader().numDocs() == 0) {
                return new ReportSearchHits(List.of(), 0);
            }
            Query luceneQuery = scopedQuery(query, organizationId, activeOnly, true);
            int from = Math.max(page, 0) * Math.max(size, 1);
            int take = Math.max(size, 1);
            TopFieldDocs docs = searcher.search(luceneQuery, from + take, CREATED_AT_DESC);
            List<IndexedReport> reports = new ArrayList<>();
            for (int i = from; i < docs.scoreDocs.length; i++) {
                reports.add(toReport(searcher.storedFields().document(docs.scoreDocs[i].doc)));
            }
            return new ReportSearchHits(List.copyOf(reports), docs.totalHits.value);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } finally {
            release(searcher);
        }
    }

    public List<SearchSuggestion> suggest(String prefix, UUID organizationId) {
        return suggest(prefix, organizationId, false, 8);
    }

    public List<SearchSuggestion> suggest(String prefix, UUID organizationId, boolean activeOnly, int limit) {
        String normalized = prefix == null ? "" : prefix.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty() || limit < 1) {
            return List.of();
        }
        IndexSearcher searcher = null;
        try {
            searcherManager.maybeRefresh();
            searcher = searcherManager.acquire();
            if (searcher.getIndexReader().numDocs() == 0) {
                return List.of();
            }
            TopFieldDocs docs = searcher.search(scopedQuery(normalized, organizationId, activeOnly, false), 40, CREATED_AT_DESC);
            LinkedHashMap<String, SearchSuggestion> suggestions = new LinkedHashMap<>();
            for (ScoreDoc scoreDoc : docs.scoreDocs) {
                IndexedReport report = toReport(searcher.storedFields().document(scoreDoc.doc));
                boolean productMatched = phraseMatches(report.productName(), prefix);
                addSuggestion(suggestions, SearchMatchKind.PRODUCT, report.productName(), prefix);
                addSuggestion(suggestions, SearchMatchKind.TEST, report.testName(), prefix);
                if (productMatched || phraseMatches(report.reportNumber(), prefix)) {
                    suggestions.putIfAbsent(
                            SearchMatchKind.REPORT.name() + '\n' + report.reportNumber(),
                            reportSuggestion(report, prefix));
                }
                addSuggestion(suggestions, SearchMatchKind.ORGANIZATION, report.organizationName(), prefix);
                if (suggestions.size() >= limit) {
                    break;
                }
            }
            return List.copyOf(suggestions.values());
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } finally {
            release(searcher);
        }
    }

    @Override
    public void close() {
        try {
            searcherManager.close();
            writer.close();
            queryAnalyzer.close();
            directory.close();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private Query scopedQuery(String raw, UUID organizationId, boolean activeOnly, boolean requireTextMatch) throws IOException {
        BooleanQuery.Builder root = new BooleanQuery.Builder();
        root.add(new TermQuery(new Term("deleted", "false")), BooleanClause.Occur.MUST);
        if (organizationId != null) {
            root.add(new TermQuery(new Term("organizationId", organizationId.toString())), BooleanClause.Occur.MUST);
        }
        if (activeOnly) {
            root.add(new TermQuery(new Term("status", "ACTIVE")), BooleanClause.Occur.MUST);
        }
        Query textQuery = textQuery(raw);
        root.add(textQuery, requireTextMatch ? BooleanClause.Occur.MUST : BooleanClause.Occur.MUST);
        return root.build();
    }

    private Query textQuery(String raw) throws IOException {
        BooleanQuery.Builder should = new BooleanQuery.Builder();
        String trimmed = raw.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        should.add(new TermQuery(new Term(NoriAnalyzers.SUGGEST_FIELD, lower)), BooleanClause.Occur.SHOULD);
        should.add(new PrefixQuery(new Term("reportNumber", lower)), BooleanClause.Occur.SHOULD);
        try (TokenStream tokens = queryAnalyzer.tokenStream(NoriAnalyzers.TEXT_FIELD, trimmed)) {
            CharTermAttribute term = tokens.addAttribute(CharTermAttribute.class);
            tokens.reset();
            while (tokens.incrementToken()) {
                String value = term.toString();
                should.add(new TermQuery(new Term(NoriAnalyzers.TEXT_FIELD, value)), BooleanClause.Occur.SHOULD);
                should.add(new PrefixQuery(new Term(NoriAnalyzers.TEXT_FIELD, value)), BooleanClause.Occur.SHOULD);
            }
            tokens.end();
        }
        BooleanQuery query = should.build();
        if (query.clauses().isEmpty()) {
            return new TermQuery(new Term(NoriAnalyzers.SUGGEST_FIELD, lower));
        }
        return query;
    }

    private Document toDocument(IndexedReport report) {
        Document document = new Document();
        document.add(new StringField("id", report.id().toString(), Field.Store.YES));
        document.add(new StringField("organizationId", report.organizationId().toString(), Field.Store.YES));
        document.add(new StringField("status", report.status(), Field.Store.YES));
        document.add(new StringField("deleted", Boolean.toString(report.deleted()), Field.Store.YES));
        document.add(new StringField("reportNumber", report.reportNumber().toLowerCase(Locale.ROOT), Field.Store.NO));
        document.add(new TextField("organizationName", report.organizationName(), Field.Store.YES));
        document.add(new TextField("reportNumberStored", report.reportNumber(), Field.Store.YES));
        document.add(new TextField("productName", report.productName(), Field.Store.YES));
        document.add(new TextField("testName", report.testName(), Field.Store.YES));
        document.add(new TextField("resultSummary", report.resultSummary(), Field.Store.YES));
        long createdAt = report.createdAt().toEpochMilli();
        document.add(new LongPoint("createdAt", createdAt));
        document.add(new NumericDocValuesField("createdAt", createdAt));
        document.add(new StoredField("createdAt", createdAt));
        document.add(new TextField(NoriAnalyzers.TEXT_FIELD, concatenatedText(report), Field.Store.NO));
        addSuggest(document, report.productName());
        addSuggest(document, report.testName());
        addSuggest(document, report.reportNumber());
        addSuggest(document, report.organizationName());
        addSuggest(document, report.resultSummary());
        return document;
    }

    private IndexedReport toReport(Document document) {
        return new IndexedReport(
                UUID.fromString(document.get("id")),
                UUID.fromString(document.get("organizationId")),
                document.get("organizationName"),
                document.get("reportNumberStored"),
                document.get("productName"),
                document.get("testName"),
                document.get("resultSummary"),
                document.get("status"),
                Boolean.parseBoolean(document.get("deleted")),
                Instant.ofEpochMilli(document.getField("createdAt").numericValue().longValue()));
    }

    private static SearchSuggestion reportSuggestion(IndexedReport report, String query) {
        String display = Stream.of(report.reportNumber(), report.productName(), report.testName())
                .filter(part -> part != null && !part.isBlank())
                .collect(Collectors.joining(" · "));
        return new SearchSuggestion(
                SearchMatchKind.REPORT,
                report.reportNumber(),
                SearchHighlighter.highlight(display, query));
    }

    private void addSuggestion(
            LinkedHashMap<String, SearchSuggestion> suggestions,
            SearchMatchKind kind,
            String phrase,
            String query) {
        if (!phraseMatches(phrase, query)) {
            return;
        }
        suggestions.putIfAbsent(kind.name() + '\n' + phrase, new SearchSuggestion(
                kind,
                phrase,
                SearchHighlighter.highlight(phrase, query)));
    }

    private boolean phraseMatches(String phrase, String query) {
        if (phrase == null || phrase.isBlank()) {
            return false;
        }
        String prefix = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return SearchHighlighter.matches(phrase, prefix) || noriTokensContain(phrase, prefix);
    }

    private boolean noriTokensContain(String phrase, String prefix) {
        try (TokenStream tokens = queryAnalyzer.tokenStream(NoriAnalyzers.TEXT_FIELD, phrase)) {
            CharTermAttribute term = tokens.addAttribute(CharTermAttribute.class);
            tokens.reset();
            while (tokens.incrementToken()) {
                if (term.toString().startsWith(prefix) || term.toString().equals(prefix)) {
                    tokens.end();
                    return true;
                }
            }
            tokens.end();
            return false;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static void addSuggest(Document document, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        document.add(new TextField(NoriAnalyzers.SUGGEST_FIELD, value, Field.Store.NO));
    }

    private static String concatenatedText(IndexedReport report) {
        return String.join(
                " ",
                report.productName(),
                report.testName(),
                report.resultSummary(),
                report.organizationName(),
                report.reportNumber());
    }

    private void release(IndexSearcher searcher) {
        if (searcher == null) {
            return;
        }
        try {
            searcherManager.release(searcher);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
