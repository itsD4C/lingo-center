package com.lingo.repository;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.DuplicateIdException;
import com.lingo.exception.EntityNotFoundException;
import com.lingo.exception.StorageException;
import com.lingo.model.Identifiable;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Template Method base class for CSV-backed repositories using LinkedHashMap for O(1) ID lookup
 * and atomic temp-file writes to prevent partial/corrupted files on crash.
 */
public abstract class AbstractCsvRepository<T extends Identifiable<String>> implements Repository<T, String> {
    protected final Path storageFile;
    protected final CenterPolicy policy;
    protected final Map<String, T> store = new LinkedHashMap<>();

    protected AbstractCsvRepository(Path storageFile, CenterPolicy policy) {
        this.storageFile = Objects.requireNonNull(storageFile, "storageFile");
        this.policy = Objects.requireNonNull(policy, "policy");
    }

    protected abstract List<String> getHeaderColumns();

    protected abstract List<String> serialize(T entity);

    protected abstract T deserialize(List<String> columns);

    protected final void load() {
        store.clear();
        if (!Files.exists(storageFile)) {
            return;
        }
        try (BufferedReader reader = Files.newBufferedReader(storageFile, StandardCharsets.UTF_8)) {
            List<CsvCodec.ParsedCsvRecord> records = CsvCodec.readRecords(reader);
            for (int i = 1; i < records.size(); i++) {
                T entity = deserialize(records.get(i).getCells());
                if (store.containsKey(entity.getId())) {
                    throw new DuplicateIdException(
                            "Du lieu luu tru bi trung ID '" + entity.getId() + "' trong file: " + storageFile
                    );
                }
                store.put(entity.getId(), entity);
            }
        } catch (IOException ex) {
            throw new StorageException("Khong the doc du lieu tu file: " + storageFile, ex);
        }
    }

    protected final void persist() {
        try {
            Path parent = storageFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tempFile = storageFile.resolveSibling(storageFile.getFileName() + ".tmp");
            try (BufferedWriter writer = Files.newBufferedWriter(tempFile, StandardCharsets.UTF_8)) {
                writer.write(CsvCodec.UTF8_BOM);
                writer.write(CsvCodec.encodeRow(getHeaderColumns()));
                writer.newLine();
                for (T entity : store.values()) {
                    writer.write(CsvCodec.encodeRow(serialize(entity)));
                    writer.newLine();
                }
            }
            try {
                Files.move(tempFile, storageFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tempFile, storageFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new StorageException("Khong the luu du lieu ra file: " + storageFile, ex);
        }
    }

    @Override
    public void save(T entity) {
        if (entity == null) {
            throw new IllegalArgumentException("Entity khong duoc null.");
        }
        String id = entity.getId();
        if (store.containsKey(id)) {
            throw new DuplicateIdException("ID da ton tai: " + id);
        }
        store.put(id, entity);
        persist();
    }

    @Override
    public void saveAll(Collection<T> entities) {
        if (entities == null || entities.isEmpty()) {
            return;
        }
        Map<String, T> staged = new LinkedHashMap<>();
        for (T entity : entities) {
            if (entity == null) {
                throw new IllegalArgumentException("Entity trong batch khong duoc null.");
            }
            String id = entity.getId();
            if (store.containsKey(id) || staged.containsKey(id)) {
                throw new DuplicateIdException("Trung ID trong batch luu tru: " + id);
            }
            staged.put(id, entity);
        }
        store.putAll(staged);
        persist();
    }

    @Override
    public void update(T entity) {
        if (entity == null) {
            throw new IllegalArgumentException("Entity khong duoc null.");
        }
        String id = entity.getId();
        if (!store.containsKey(id)) {
            throw new EntityNotFoundException("Khong tim thay ban ghi de cap nhat voi ID: " + id);
        }
        store.put(id, entity);
        persist();
    }

    @Override
    public Optional<T> findById(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<T> findAll() {
        return new ArrayList<>(store.values());
    }

    @Override
    public boolean existsById(String id) {
        return id != null && store.containsKey(id);
    }

    @Override
    public boolean deleteById(String id) {
        if (id == null || !store.containsKey(id)) {
            return false;
        }
        store.remove(id);
        persist();
        return true;
    }

    @Override
    public int count() {
        return store.size();
    }
}
