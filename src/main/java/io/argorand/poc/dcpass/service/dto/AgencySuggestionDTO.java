package io.argorand.poc.dcpass.service.dto;

import java.io.Serializable;

/**
 * One agency from {@code agency_catalog}, identified by acronym.
 */
public class AgencySuggestionDTO implements Serializable {

    private String acronym;
    private String name;
    private String code;

    public AgencySuggestionDTO() {}

    public AgencySuggestionDTO(String acronym, String name, String code) {
        this.acronym = acronym;
        this.name = name;
        this.code = code;
    }

    public String getAcronym() {
        return acronym;
    }

    public void setAcronym(String acronym) {
        this.acronym = acronym;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }
}
