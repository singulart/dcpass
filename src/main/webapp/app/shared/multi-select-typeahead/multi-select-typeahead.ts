import { Component, ElementRef, HostListener, inject, input, model, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ParamMap } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { Observable, Subject, catchError, debounceTime, of, switchMap } from 'rxjs';

export interface TypeaheadOption {
  value: string;
  label: string;
}

export function readRepeatedQueryParam(params: ParamMap, name: string): string[] {
  return params
    .getAll(name)
    .map(value => value.trim())
    .filter(value => value.length > 0);
}

/** Keep labels already chosen in this session when the route round-trips the same values. */
export function restoreTypeaheadSelections(params: ParamMap, name: string, current: TypeaheadOption[]): TypeaheadOption[] {
  return readRepeatedQueryParam(params, name).map(value => current.find(option => option.value === value) ?? { value, label: value });
}

@Component({
  selector: 'jhi-multi-select-typeahead',
  templateUrl: './multi-select-typeahead.html',
  imports: [FormsModule, FontAwesomeModule],
})
export class MultiSelectTypeahead {
  readonly label = input.required<string>();
  readonly placeholder = input('Type to search');
  readonly dataCyPrefix = input.required<string>();
  readonly search = input.required<(term: string) => Observable<TypeaheadOption[]>>();
  readonly selected = model<TypeaheadOption[]>([]);

  readonly term = signal('');
  readonly suggestions = signal<TypeaheadOption[]>([]);
  readonly open = signal(false);
  readonly loading = signal(false);
  /** Index of the suggestion highlighted with the arrow keys. `-1` means none. */
  readonly activeIndex = signal(-1);

  private readonly host = inject(ElementRef);
  private readonly term$ = new Subject<string>();

  constructor() {
    this.term$
      .pipe(
        debounceTime(150),
        switchMap(term => this.lookup(term)),
        takeUntilDestroyed(),
      )
      .subscribe(options => {
        const selectedValues = new Set(this.selected().map(option => option.value));
        this.suggestions.set(options.filter(option => !selectedValues.has(option.value)));
        this.activeIndex.set(-1);
        this.loading.set(false);
      });
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    if (!this.host.nativeElement.contains(event.target)) {
      this.open.set(false);
    }
  }

  onTermChange(value: string): void {
    const ready = value.trim().length >= 2;
    this.term.set(value);
    this.open.set(ready);
    this.loading.set(ready);
    this.activeIndex.set(-1);
    if (!ready) {
      this.suggestions.set([]);
    }
    this.term$.next(value);
  }

  onInputKeydown(event: KeyboardEvent): void {
    const options = this.suggestions();
    if (!this.open() || this.loading() || options.length === 0) {
      return;
    }
    const current = this.activeIndex();
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      this.activeIndex.set(current < 0 ? 0 : Math.min(current + 1, options.length - 1));
      this.scrollActiveIntoView();
    } else if (event.key === 'ArrowUp') {
      event.preventDefault();
      this.activeIndex.set(current < 0 ? options.length - 1 : Math.max(current - 1, 0));
      this.scrollActiveIntoView();
    } else if (event.key === 'Enter' && current >= 0 && current < options.length) {
      event.preventDefault();
      this.select(options[current]);
    }
  }

  select(option: TypeaheadOption): void {
    if (!this.selected().some(current => current.value === option.value)) {
      this.selected.set([...this.selected(), option]);
    }
    this.term.set('');
    this.suggestions.set([]);
    this.activeIndex.set(-1);
    this.open.set(false);
    this.loading.set(false);
  }

  remove(option: TypeaheadOption): void {
    this.selected.set(this.selected().filter(current => current.value !== option.value));
  }

  private lookup(term: string): Observable<TypeaheadOption[]> {
    const query = term.trim();
    if (query.length < 2) {
      this.loading.set(false);
      this.open.set(false);
      return of([]);
    }
    this.loading.set(true);
    this.open.set(true);
    return this.search()(query).pipe(catchError(() => of([])));
  }

  private scrollActiveIntoView(): void {
    const index = this.activeIndex();
    const option = this.host.nativeElement.querySelectorAll('[role="option"]')[index] as HTMLElement | undefined;
    option?.scrollIntoView({ block: 'nearest' });
  }
}
