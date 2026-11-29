package vn.edu.iuh.fit.tourbooking.ai;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Kho vector lưu tệp JSON (SimpleVectorStore) - chế độ "file", dùng cho kiểm thử trên H2 vì H2 không có kiểu VECTOR.
public class FileTourVectorStore extends SimpleVectorStore implements TourVectorStore {

    public FileTourVectorStore(EmbeddingModel embeddingModel) {
        super(SimpleVectorStore.builder(embeddingModel));
    }

    @Override
    public Set<String> ids() {
        return Set.copyOf(store.keySet());
    }

    @Override
    public int size() {
        return store.size();
    }

    @Override
    public void clearAll() {
        store.clear();
    }

    @Override
    public int replaceAll(List<Document> documents) {
        if (!documents.isEmpty()) {
            add(documents);
        }
        Set<String> keep = new HashSet<>();
        documents.forEach(d -> keep.add(d.getId()));
        List<String> stale = ids().stream().filter(id -> !keep.contains(id)).toList();
        if (!stale.isEmpty()) {
            delete(stale);
        }
        return stale.size();
    }
}
