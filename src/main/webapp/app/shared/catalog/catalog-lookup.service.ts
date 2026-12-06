import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';

import { Observable, map } from 'rxjs';

import { ApplicationConfigService } from 'app/core/config/application-config.service';
import { TypeaheadOption } from 'app/shared/multi-select-typeahead/multi-select-typeahead';

interface AgencySuggestion {
  acronym: string;
  name?: string | null;
  code?: string | null;
}

@Injectable({ providedIn: 'root' })
export class CatalogLookupService {
  private readonly http = inject(HttpClient);
  private readonly applicationConfigService = inject(ApplicationConfigService);
  private readonly agenciesUrl = this.applicationConfigService.getEndpointFor('api/agencies');
  private readonly suppliersUrl = this.applicationConfigService.getEndpointFor('api/suppliers');

  searchAgencies(term: string): Observable<TypeaheadOption[]> {
    return this.http.get<AgencySuggestion[]>(this.agenciesUrl, { params: { q: term } }).pipe(map(agencies => agencies.map(agencyLabel)));
  }

  searchSuppliers(term: string): Observable<TypeaheadOption[]> {
    return this.http
      .get<string[]>(this.suppliersUrl, { params: { q: term } })
      .pipe(map(names => names.map(name => ({ value: name, label: name }))));
  }
}

function agencyLabel(agency: AgencySuggestion): TypeaheadOption {
  const name = agency.name?.trim();
  const code = agency.code?.trim();
  const details = [name, code].filter((part): part is string => !!part).join(', ');
  return {
    value: agency.acronym,
    label: details ? `${agency.acronym} — ${details}` : agency.acronym,
  };
}
