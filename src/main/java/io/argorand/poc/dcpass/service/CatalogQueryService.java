package io.argorand.poc.dcpass.service;

import io.argorand.poc.dcpass.service.dto.AgencySuggestionDTO;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Substring search over the agency and supplier materialized views.
 * Matches are ordered by how closely a whole word resembles the query.
 * Each call returns at most 20 rows and retains nothing on the heap.
 */
@Service
@Transactional(readOnly = true)
public class CatalogQueryService {

    private static final int MIN_QUERY_LENGTH = 2;
    private static final int LIMIT = 20;

    private static final String AGENCY_SQL =
        """
            SELECT acronym, name, code
            FROM agency_catalog
            WHERE acronym ILIKE ('%' || ? || '%') ESCAPE '\\'
               OR names ILIKE ('%' || ? || '%') ESCAPE '\\'
               OR codes ILIKE ('%' || ? || '%') ESCAPE '\\'
            ORDER BY
                GREATEST(
                    strict_word_similarity(?, acronym),
                    strict_word_similarity(?, coalesce(names, '')),
                    strict_word_similarity(?, coalesce(codes, ''))
                ) DESC,
                acronym
            LIMIT\s""" +
        LIMIT;

    private static final String SUPPLIER_SQL =
        """
            SELECT name
            FROM supplier_catalog
            WHERE name ILIKE ('%' || ? || '%') ESCAPE '\\'
            ORDER BY strict_word_similarity(?, name) DESC, similarity(name, ?) DESC, name
            LIMIT\s""" +
        LIMIT;

    private final JdbcTemplate jdbcTemplate;

    public CatalogQueryService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * @param q fragment matched against agency name, acronym, or code
     * @return matching agencies, closest word first
     */
    public List<AgencySuggestionDTO> searchAgencies(String q) {
        String term = term(q);
        if (term == null) {
            return List.of();
        }
        String fragment = escapeLike(term);
        return jdbcTemplate.query(
            AGENCY_SQL,
            (rs, rowNum) -> new AgencySuggestionDTO(rs.getString("acronym"), rs.getString("name"), rs.getString("code")),
            fragment,
            fragment,
            fragment,
            term,
            term,
            term
        );
    }

    /**
     * @param q fragment matched against the supplier name
     * @return matching supplier names, closest word first
     */
    public List<String> searchSuppliers(String q) {
        String term = term(q);
        if (term == null) {
            return List.of();
        }
        return jdbcTemplate.query(SUPPLIER_SQL, (rs, rowNum) -> rs.getString("name"), escapeLike(term), term, term);
    }

    /**
     * @return the trimmed query, or {@code null} when it is too short to search
     */
    private static String term(String q) {
        if (q == null) {
            return null;
        }
        String trimmed = q.trim();
        if (trimmed.length() < MIN_QUERY_LENGTH) {
            return null;
        }
        return trimmed;
    }

    private static String escapeLike(String term) {
        return term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
