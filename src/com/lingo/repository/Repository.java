package com.lingo.repository;

import com.lingo.model.Identifiable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Generic persistence contract decoupling business services from storage mechanisms.
 *
 * @param <T>  entity type
 * @param <ID> identifier type
 */
public interface Repository<T extends Identifiable<ID>, ID> {
    void save(T entity);

    void saveAll(Collection<T> entities);

    void update(T entity);

    Optional<T> findById(ID id);

    List<T> findAll();

    boolean existsById(ID id);

    boolean deleteById(ID id);

    int count();
}
