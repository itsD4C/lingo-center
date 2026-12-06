package com.lingo.model;

/**
 * Contract for domain entities that expose a unique identifier.
 *
 * @param <ID> identifier type
 */
public interface Identifiable<ID> {
    ID getId();
}
