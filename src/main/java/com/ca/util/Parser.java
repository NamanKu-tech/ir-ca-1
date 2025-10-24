package com.ca.util;

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;

import javax.print.Doc;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Parser {
    private Parser() {}

    /** Parse cran.all.1400 → List of Lucene Documents (id,title,abstract,contents). */
    public static List<Document> parseCranToDocuments(Path file) throws IOException {
        List<Document> out = new ArrayList<>();
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);

        String id = null, sec = null;
        StringBuilder title = new StringBuilder(), abs = new StringBuilder();

        for (String s : lines) {
            if (s.startsWith(".I ")) {
                if (id != null) out.add(toDoc(id, title.toString().trim(), abs.toString().trim()));
                id = s.substring(3).trim();
                title.setLength(0); abs.setLength(0); sec = null; continue;
            }
            if (s.equals(".T")) { sec = "T"; continue; }
            if (s.equals(".W")) { sec = "W"; continue; }
            if (s.startsWith(".")) { sec = null; continue; }
            if ("T".equals(sec)) title.append(s).append(' ');
            if ("W".equals(sec)) abs.append(s).append(' ');
        }
        if (id != null) out.add(toDoc(id, title.toString().trim(), abs.toString().trim()));
        return out;
    }

    private static Document toDoc(String id, String title, String abs) {
        Document d = new Document();
        d.add(new StringField("id", id, Field.Store.YES));
        d.add(new TextField("title", title, Field.Store.YES));
        d.add(new TextField("abstract", abs, Field.Store.YES));
        d.add(new TextField("contents", (title + " " + abs).trim(), Field.Store.NO));
        return d;
    }

    public static Map<String,String> parseQueriesToMap(Path path) throws IOException {
        LinkedHashMap<String,String> out = new LinkedHashMap<>();
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);

        String id = null; StringBuilder body = new StringBuilder(); boolean inW = false;
        for (String s : lines) {
            if (s.startsWith(".I ")) {
                if (id != null) { out.put(id, body.toString().trim()); body.setLength(0); }
                id = s.substring(3).trim(); inW = false; continue;
            }
            if (s.equals(".W")) { inW = true; continue; }
            if (s.startsWith(".")) { inW = false; continue; }
            if (inW) body.append(s).append(' ');
        }
        if (id != null) out.put(id, body.toString().trim());
        return out;
    }
}