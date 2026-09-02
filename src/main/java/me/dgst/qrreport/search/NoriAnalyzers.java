package me.dgst.qrreport.search;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.LowerCaseFilter;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.Tokenizer;
import org.apache.lucene.analysis.core.KeywordTokenizer;
import org.apache.lucene.analysis.ko.KoreanAnalyzer;
import org.apache.lucene.analysis.ko.KoreanPartOfSpeechStopFilter;
import org.apache.lucene.analysis.ko.KoreanTokenizer.DecompoundMode;
import org.apache.lucene.analysis.miscellaneous.PerFieldAnalyzerWrapper;
import org.apache.lucene.analysis.ngram.EdgeNGramTokenFilter;

import java.util.Map;

final class NoriAnalyzers {

    static final String TEXT_FIELD = "text";
    static final String SUGGEST_FIELD = "suggest";

    private NoriAnalyzers() {
    }

    static Analyzer korean() {
        return new KoreanAnalyzer(null, DecompoundMode.MIXED, KoreanPartOfSpeechStopFilter.DEFAULT_STOP_TAGS, false);
    }

    static Analyzer indexAnalyzer() {
        return new PerFieldAnalyzerWrapper(korean(), Map.of(SUGGEST_FIELD, new EdgeNGramKeywordAnalyzer()));
    }

    private static final class EdgeNGramKeywordAnalyzer extends Analyzer {
        @Override
        protected TokenStreamComponents createComponents(String fieldName) {
            Tokenizer tokenizer = new KeywordTokenizer(1024);
            TokenStream stream = new LowerCaseFilter(tokenizer);
            stream = new EdgeNGramTokenFilter(stream, 1, 25, true);
            return new TokenStreamComponents(tokenizer, stream);
        }
    }
}
