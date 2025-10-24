package com.ca;

import com.ca.enums.AnalyserType;
import com.ca.factory.AnalyserFactory;
import com.ca.util.Parser;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.document.*;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.queryparser.classic.QueryParser;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.search.similarities.BM25Similarity;
import org.apache.lucene.search.similarities.ClassicSimilarity;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

public class App {
    private static final String INDEX_DIRECTORY = "/Users/naman/sem_1_2025_26/information_retreival/workspace/ir-ca-1/index";
    private static final String OUTPUT_DIRECTORY = "/Users/naman/sem_1_2025_26/information_retreival/workspace/ir-ca-1/output";
    private Analyzer[] analyzer;
    private final Path indexPath;
    private final Path docsPath;
    private final Path outputPath;
    private final Path queryPath;

    public App(Path docsPath, Path indexPath, Path outputPath, Path queryPath) throws IOException {
        this.docsPath = docsPath;
        this.indexPath = indexPath;
        this.outputPath = outputPath;
        this.queryPath = queryPath;
    }

    public static void main(String[] args) {
      try (Scanner sc = new Scanner(System.in)) {
          System.out.print("Enter path for index directory: ");
          Path indexDir = Paths.get(sc.nextLine().trim());
          System.out.print("Enter path for output directory: ");
          Path outputDir = Paths.get(sc.nextLine().trim());
          System.out.print("Enter path to cran.all.1400 file: ");
          Path docsPath = Paths.get(sc.nextLine().trim());
          System.out.print("Enter path to cran.qry file: ");
          Path queryPath = Paths.get(sc.nextLine().trim());
          App app = new App(docsPath, indexDir, outputDir, queryPath);
          while(true) {
              System.out.println("""
                      Select one of the following options:
                      1 - Build Index
                      2 - Run Cranfield Queries
                      0 - Exit
                  """);

              System.out.print("Enter option: ");
              int opt = Integer.parseInt(sc.nextLine().trim());

              switch (opt) {
                  case 1 -> app.buildAllIndexes();
                  case 2 -> app.runQueriesInteractive(sc);
                  default -> {
                      System.out.println("Exiting...");
                      return;
                  }
              }
          }
      } catch (Exception e) {
          e.printStackTrace();
      }
    }

    public void buildAllIndexes() throws Exception {
        // Parse Cranfield documents once
        List<Document> docs = Parser.parseCranToDocuments(docsPath);
        for (AnalyserType type : AnalyserType.values()) {
            Analyzer analyzer = AnalyserFactory.create(type);

            // create subfolder for each analyzer under ../index/
            Path outDir = indexPath.resolve(type.name().toLowerCase());;
            Files.createDirectories(outDir);

            IndexWriterConfig config = new IndexWriterConfig(analyzer);
            config.setOpenMode(IndexWriterConfig.OpenMode.CREATE);

            try (Directory dir = FSDirectory.open(outDir);
                 IndexWriter writer = new IndexWriter(dir, config)) {

                writer.addDocuments(docs);
                writer.commit();

                System.out.printf("Indexed %d docs → %s (Analyzer: %s)%n",
                        docs.size(), outDir.toAbsolutePath(), type);
            } finally {
                analyzer.close();
            }
        }
    }
    public void runQueriesInteractive(Scanner sc) throws Exception {
        Path runsDir = outputPath;
        Files.createDirectories(runsDir);

        final int k = 50;
        final boolean useAnd = true;// output-true, output_2 - false
        final float k1 = 1.2f, b = 0.75f;
        final String[] scorers = {"bm25", "vsm"};

        for (AnalyserType at : AnalyserType.values()) {
            Path indexDir = indexPath.resolve(at.name().toLowerCase());;;
            if (!Files.isDirectory(indexDir)) {
                System.out.printf("Skipping missing index: %s%n", indexDir.toAbsolutePath());
                continue;
            }

            Analyzer analyzer = AnalyserFactory.create(at);
            for (String sim : scorers) {
                Path runOut = runsDir.resolve("cran_" + at.name().toLowerCase() + "_" + sim + ".txt");
                String tag  = "run_" + at.name().toLowerCase() + "_" + sim;
                runOne(queryPath, indexDir, analyzer, sim, useAnd, k, k1, b, runOut, tag);
            }
            analyzer.close();
        }

        System.out.println("\nDone. All run files saved in: " + runsDir.toAbsolutePath());
    }

    private static void runOne(Path queriesFile,
                               Path indexDir,
                               Analyzer analyzer,
                               String sim,
                               boolean useAnd,
                               int k,
                               float k1,
                               float b,
                               Path runOut,
                               String runname) throws Exception {

        try (Directory dir = FSDirectory.open(indexDir);
             DirectoryReader reader = DirectoryReader.open(dir);
             BufferedWriter out = Files.newBufferedWriter(runOut, StandardCharsets.UTF_8,
                     StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {

            IndexSearcher searcher = new IndexSearcher(reader);
            searcher.setSimilarity("vsm".equals(sim) ? new ClassicSimilarity() : new BM25Similarity(k1, b));

            QueryParser parser = new QueryParser("contents", analyzer);
            parser.setDefaultOperator(useAnd ? QueryParser.Operator.AND : QueryParser.Operator.OR);

            List<String> qtexts = new ArrayList<>(Parser.parseQueriesToMap(queriesFile).values());

            for (int i = 0; i < qtexts.size(); i++) {
                int qnum = i + 1;
                String qtext = qtexts.get(i);
                String cleaned = org.apache.lucene.queryparser.classic.QueryParser.escape(qtext)
                        .replace("*", " ")
                        .replace("?", " ")
                        .replaceAll("[()\\[\\]{}\"^~:/\\\\]", " ")
                        .replaceAll("\\s+", " ")
                        .trim();
                if (cleaned.isEmpty()) continue;

                TopDocs td = searcher.search(parser.parse(cleaned), k);
                int rank = 1;
                for (ScoreDoc sd : td.scoreDocs) {
                    String docid = searcher.doc(sd.doc).get("id");
                    out.write(String.format("%d Q0 %s %d %.6f %s%n",
                            qnum, docid, rank++, sd.score, runname));
                }
            }

            System.out.printf("→ %s | %s | %s%n",
                    indexDir.getFileName(), sim.toUpperCase(), runOut.getFileName());
        }
    }

    trec_eval -m map -m P.5 -m P.10 cranqrel.trec output/cran_english_bm25.txt
}
