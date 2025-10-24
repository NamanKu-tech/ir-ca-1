package com.ca.factory;

import com.ca.enums.AnalyserType;
import lombok.Builder;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.core.KeywordAnalyzer;
import org.apache.lucene.analysis.core.SimpleAnalyzer;
import org.apache.lucene.analysis.core.StopAnalyzer;
import org.apache.lucene.analysis.core.WhitespaceAnalyzer;
import org.apache.lucene.analysis.custom.CustomAnalyzer;
import org.apache.lucene.analysis.en.EnglishAnalyzer;
import org.apache.lucene.analysis.standard.StandardAnalyzer;

import java.io.IOException;

@Builder
public class AnalyserFactory {

    public static Analyzer create(AnalyserType type) {
        try {
            return switch (type) {
                // --- Built-in Lucene analyzers ---
                case STANDARD -> new StandardAnalyzer();

                case STOP -> new StopAnalyzer(EnglishAnalyzer.ENGLISH_STOP_WORDS_SET);
                case SIMPLE -> new SimpleAnalyzer();
                case WHITESPACE -> new WhitespaceAnalyzer();
                case KEYWORD -> new KeywordAnalyzer();
                case ENGLISH -> new EnglishAnalyzer();
                case PORTER -> CustomAnalyzer.builder()
                        .withTokenizer("standard")
                        .addTokenFilter("lowercase")
                        .addTokenFilter("stop")
                        .addTokenFilter("porterstem")
                        .addTokenFilter("capitalization")
                        .build();

                case KSTEM -> CustomAnalyzer.builder()
                        .withTokenizer("standard")
                        .addTokenFilter("lowercase")
                        .addTokenFilter("englishpossessive")
                        .addTokenFilter("stop")
                        .addTokenFilter("kstem")
                        .build();
            };
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
