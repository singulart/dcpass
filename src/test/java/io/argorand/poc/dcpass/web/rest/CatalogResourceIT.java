package io.argorand.poc.dcpass.web.rest;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.argorand.poc.dcpass.IntegrationTest;
import io.argorand.poc.dcpass.domain.PassContract;
import io.argorand.poc.dcpass.domain.PassPayment;
import io.argorand.poc.dcpass.domain.PurchaseOrder;
import io.argorand.poc.dcpass.repository.PassContractRepository;
import io.argorand.poc.dcpass.repository.PassPaymentRepository;
import io.argorand.poc.dcpass.repository.PurchaseOrderRepository;
import io.argorand.poc.dcpass.service.CatalogRefreshService;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Integration tests for the shared agency and supplier type-ahead lookups.
 */
@IntegrationTest
@AutoConfigureMockMvc
class CatalogResourceIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PassContractRepository passContractRepository;

    @Autowired
    private PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    private PassPaymentRepository passPaymentRepository;

    @Autowired
    private CatalogRefreshService catalogRefreshService;

    private String suffix;
    private Long contractId;
    private Long purchaseOrderId;
    private Long paymentId;

    @BeforeEach
    void insertCatalogRows() {
        suffix = UUID.randomUUID().toString().replace("-", "");
        PassContract contract = new PassContract()
            .agencyAcronym("ACRCT" + suffix)
            .agencyName("NameCT" + suffix)
            .agency("CodCT" + suffix)
            .supplier("AlphaSup" + suffix);
        contractId = passContractRepository.save(contract).getId();

        PurchaseOrder purchaseOrder = new PurchaseOrder()
            .agencyAcronym("ACRPO" + suffix)
            .agencyName("NamePO" + suffix)
            .agencyCode("CodPO" + suffix)
            .supplier("BravoSup" + suffix);
        purchaseOrderId = purchaseOrderRepository.save(purchaseOrder).getId();

        PassPayment payment = new PassPayment()
            .agencyAcronym("ACRPY" + suffix)
            .agencyName("NamePY" + suffix)
            .agencyCode("CodPY" + suffix)
            .supplierName("CharlieSup" + suffix);
        paymentId = passPaymentRepository.save(payment).getId();
        catalogRefreshService.refreshNow();
    }

    @AfterEach
    void removeCatalogRows() {
        if (contractId != null) {
            passContractRepository.deleteById(contractId);
        }
        if (purchaseOrderId != null) {
            purchaseOrderRepository.deleteById(purchaseOrderId);
        }
        if (paymentId != null) {
            passPaymentRepository.deleteById(paymentId);
        }
        catalogRefreshService.refreshNow();
    }

    @Test
    void shortQueryReturnsNoSuggestions() throws Exception {
        mockMvc
            .perform(get("/api/agencies").param("q", "a"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(get("/api/suppliers").param("q", "b")).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void findsAgenciesByNameAcronymOrCodeFromAnyEntity() throws Exception {
        mockMvc
            .perform(get("/api/agencies").param("q", "namect" + suffix))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].acronym").value(hasItem("ACRCT" + suffix)));

        mockMvc
            .perform(get("/api/agencies").param("q", "acrpo" + suffix))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].acronym").value(hasItem("ACRPO" + suffix)));

        mockMvc
            .perform(get("/api/agencies").param("q", "codpy" + suffix))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].acronym").value(hasItem("ACRPY" + suffix)));
    }

    @Test
    void ranksExactAcronymBeforeANameThatContainsIt() throws Exception {
        String mark = suffix.substring(0, 4);
        String acronym = "DISB" + mark;
        String other = "AAAA" + mark;
        PassContract exact = new PassContract().agencyAcronym(acronym).agencyName("Office " + suffix).agency("Code" + suffix);
        Long exactId = passContractRepository.save(exact).getId();
        PassContract mentionedInName = new PassContract()
            .agencyAcronym(other)
            .agencyName("Office of Disbursement " + suffix)
            .agency("Other" + suffix);
        Long mentionedInNameId = passContractRepository.save(mentionedInName).getId();
        try {
            catalogRefreshService.refreshNow();

            mockMvc
                .perform(get("/api/agencies").param("q", "DISB"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].acronym").value(acronym))
                .andExpect(jsonPath("$[1].acronym").value(other));

            mockMvc
                .perform(get("/api/agencies").param("q", acronym))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].acronym").value(acronym));
        } finally {
            passContractRepository.deleteById(exactId);
            passContractRepository.deleteById(mentionedInNameId);
        }
    }

    @Test
    void findsSuppliersFromContractsAndPayments() throws Exception {
        mockMvc
            .perform(get("/api/suppliers").param("q", "alphasup" + suffix))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").value(hasItem("AlphaSup" + suffix)));

        mockMvc
            .perform(get("/api/suppliers").param("q", "charliesup" + suffix))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").value(hasItem("CharlieSup" + suffix)));
    }

    @Test
    void ranksCloserSupplierNameBeforeALongerNameThatContainsTheSameWord() throws Exception {
        String token = "QX" + suffix.substring(0, 6);
        String close = token + " Supply";
        String distant = "Office of " + token + " Services International " + suffix;
        PassContract closeContract = new PassContract().agencyAcronym("QXCL" + suffix.substring(0, 4)).supplier(close);
        Long closeId = passContractRepository.save(closeContract).getId();
        PassContract distantContract = new PassContract().agencyAcronym("QXDS" + suffix.substring(0, 4)).supplier(distant);
        Long distantId = passContractRepository.save(distantContract).getId();
        try {
            catalogRefreshService.refreshNow();

            mockMvc
                .perform(get("/api/suppliers").param("q", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(close))
                .andExpect(jsonPath("$[1]").value(distant));
        } finally {
            passContractRepository.deleteById(closeId);
            passContractRepository.deleteById(distantId);
        }
    }
}
