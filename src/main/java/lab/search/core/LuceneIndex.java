package lab.search.core;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.*;
import org.apache.lucene.index.*;
import org.apache.lucene.queryparser.classic.QueryParser;
import org.apache.lucene.search.*;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.MMapDirectory;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class LuceneIndex implements Closeable {

    private static final String FIELD_ID = "id";
    private static final String FIELD_TEXT = "text";

    private final Directory dir;
    private final Analyzer analyzer;
    private final IndexWriter writer;
    private final SearcherManager searcherManager;

    public LuceneIndex(Path indexDir) throws IOException {
        Files.createDirectories(indexDir);

        this.dir = new MMapDirectory(indexDir);
        this.analyzer = new StandardAnalyzer();

        IndexWriterConfig cfg = new IndexWriterConfig(analyzer);
        cfg.setOpenMode(IndexWriterConfig.OpenMode.CREATE_OR_APPEND);
        this.writer = new IndexWriter(dir, cfg);

        this.searcherManager = new SearcherManager(writer, new SearcherFactory());
    }

    public void upsert(String id, String text) throws IOException {
        Document doc = new Document();
        doc.add(new StringField(FIELD_ID, id, Field.Store.YES));
        doc.add(new TextField(FIELD_TEXT, text, Field.Store.YES));

        writer.updateDocument(new Term(FIELD_ID, id), doc);
    }

    public void delete(String id) throws IOException {
        writer.deleteDocuments(new Term(FIELD_ID, id));
    }

    public void commitAndRefresh() throws IOException {
        writer.commit();
        searcherManager.maybeRefreshBlocking();
    }

    public List<Hit> searchText(String query, int topK) throws Exception {
        int k = Math.max(1, topK);

        IndexSearcher searcher = searcherManager.acquire();
        try {
            QueryParser parser = new QueryParser(FIELD_TEXT, analyzer);
            Query q = parser.parse(query);

            TopDocs docs = searcher.search(q, k);
            List<Hit> hits = new ArrayList<>(docs.scoreDocs.length);

            for (ScoreDoc sd : docs.scoreDocs) {
                Document d = searcher.doc(sd.doc);
                hits.add(new Hit(d.get(FIELD_ID), sd.score, d.get(FIELD_TEXT)));
            }

            return hits;
        } finally {
            searcherManager.release(searcher);
        }
    }

    public String getTextById(String id) throws IOException {
        IndexSearcher searcher = searcherManager.acquire();
        try {
            Query q = new TermQuery(new Term(FIELD_ID, id));
            TopDocs td = searcher.search(q, 1);
            if (td.scoreDocs.length == 0) return null;

            Document d = searcher.doc(td.scoreDocs[0].doc);
            return d.get(FIELD_TEXT);
        } finally {
            searcherManager.release(searcher);
        }
    }

    @Override
    public void close() throws IOException {
        searcherManager.close();
        writer.close();
        analyzer.close();
        dir.close();
    }

    public record Hit(String id, float score, String text) {}
}