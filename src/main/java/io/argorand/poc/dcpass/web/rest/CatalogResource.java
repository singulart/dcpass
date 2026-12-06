package io.argorand.poc.dcpass.web.rest;

import io.argorand.poc.dcpass.service.CatalogQueryService;
import io.argorand.poc.dcpass.service.dto.AgencySuggestionDTO;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Shared agency and supplier type-ahead lookups.
 */
@RestController
@RequestMapping("/api")
public class CatalogResource {

    private static final Logger LOG = LoggerFactory.getLogger(CatalogResource.class);

    private final CatalogQueryService catalogQueryService;

    public CatalogResource(CatalogQueryService catalogQueryService) {
        this.catalogQueryService = catalogQueryService;
    }

    /**
     * {@code GET /api/agencies?q=} : agencies whose name, acronym, or code contains {@code q}.
     *
     * @param q search fragment; blank or a single character returns an empty list
     * @return at most 20 agencies, ordered by acronym
     */
    @GetMapping("/agencies")
    public ResponseEntity<List<AgencySuggestionDTO>> searchAgencies(@RequestParam(name = "q", required = false) String q) {
        LOG.debug("REST request to search agencies: {}", q);
        return ResponseEntity.ok(catalogQueryService.searchAgencies(q));
    }

    /**
     * {@code GET /api/suppliers?q=} : supplier names that contain {@code q}.
     *
     * @param q search fragment; blank or a single character returns an empty list
     * @return at most 20 supplier names
     */
    @GetMapping("/suppliers")
    public ResponseEntity<List<String>> searchSuppliers(@RequestParam(name = "q", required = false) String q) {
        LOG.debug("REST request to search suppliers: {}", q);
        return ResponseEntity.ok(catalogQueryService.searchSuppliers(q));
    }
}
