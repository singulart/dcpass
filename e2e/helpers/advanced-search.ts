import { expect, type Page } from '@playwright/test';

export type TypeaheadPrefix = 'agencyFilter' | 'supplierFilter';

export async function openAdvancedSearch(page: Page): Promise<void> {
  const toggle = page.getByTestId('advancedSearchToggle');
  if ((await toggle.getAttribute('aria-expanded')) !== 'true') {
    await toggle.click();
  }
}

/**
 * Types a fragment and waits until the suggestion appears.
 * Retries so a catalog refresh requested by the seed API can finish first.
 */
export async function expectTypeaheadOption(page: Page, prefix: TypeaheadPrefix, query: string, optionText: string): Promise<void> {
  const endpoint = prefix === 'agencyFilter' ? '/api/agencies?' : '/api/suppliers?';
  await openAdvancedSearch(page);
  const input = page.getByTestId(`${prefix}Input`);

  await expect(async () => {
    await input.fill('');
    const lookup = page.waitForResponse(
      response => response.request().method() === 'GET' && response.url().includes(endpoint) && response.ok(),
      { timeout: 10_000 },
    );
    await input.fill(query);
    await lookup;
    await expect(page.getByTestId(`${prefix}Option`).filter({ hasText: optionText }).first()).toBeVisible({ timeout: 2_000 });
  }).toPass({ timeout: 50_000 });
}

export async function selectTypeaheadOption(page: Page, prefix: TypeaheadPrefix, query: string, optionText: string): Promise<void> {
  await expectTypeaheadOption(page, prefix, query, optionText);
  await page.getByTestId(`${prefix}Option`).filter({ hasText: optionText }).first().click();
}

export function waitForEntityListResponse(page: Page, apiPath: string) {
  return page.waitForResponse(
    response =>
      response.request().method() === 'GET' &&
      response.url().includes(apiPath) &&
      !response.url().includes('/payment-summary/') &&
      response.ok(),
  );
}
