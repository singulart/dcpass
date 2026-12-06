import type { Page } from '@playwright/test';
import { expect, test } from './fixtures';
import { expectTypeaheadOption, selectTypeaheadOption, waitForEntityListResponse } from './helpers/advanced-search';
import { loginViaUI, USERS } from './helpers/auth';
import {
  createPurchaseOrdersViaApi,
  deletePurchaseOrderViaApi,
  fillPurchaseOrderForm,
  type SeedPurchaseOrder,
} from './helpers/purchase-order';

/** JHipster StringFilter operators, exercised the same way for every string property. */
const STRING_FILTER_FIELDS = [
  'poNumber',
  'poTitle',
  'agencyName',
  'agencyAcronym',
  'agencyCode',
  'status',
  'supplier',
  'requester',
  'contractNumber',
  'requisitionNumber',
  'commodityCode',
  'commodityName',
] as const satisfies ReadonlyArray<keyof SeedPurchaseOrder>;

test.describe('Purchase Orders', () => {
  let seeded: SeedPurchaseOrder[] = [];

  test.beforeAll(async ({ request }) => {
    seeded = await createPurchaseOrdersViaApi(request, 2);
  });

  test.afterAll(async ({ request }) => {
    for (const purchaseOrder of seeded) {
      await deletePurchaseOrderViaApi(request, purchaseOrder.id);
    }
  });

  test('anonymous users can list and search purchase orders', async ({ page }) => {
    const marker = seeded[0];
    await page.goto(`/purchase-order?q=${encodeURIComponent(marker.poNumber)}`);
    await expect(page.getByTestId('PurchaseOrderHeading')).toBeVisible();
    await expect(page.getByText(marker.poTitle)).toBeVisible();
  });

  for (const field of STRING_FILTER_FIELDS) {
    test.describe(`${field} filters`, () => {
      function fieldValue(order: SeedPurchaseOrder): string {
        return order[field];
      }

      function filterUrl(operator: string, ...values: string[]): string {
        const query = values.map(v => `filter[${field}.${operator}]=${encodeURIComponent(v)}`).join('&');
        return `/purchase-order?${query}`;
      }

      function row(page: Page, poTitle: string) {
        return page.locator('tr[data-cy="entityTable"]', { hasText: poTitle });
      }

      test('equals', async ({ page }) => {
        await page.goto(filterUrl('equals', fieldValue(seeded[0])));
        await expect(row(page, seeded[0].poTitle)).toBeVisible();
        await expect(row(page, seeded[1].poTitle)).toHaveCount(0);
      });

      test('notEquals', async ({ page }) => {
        const excluded = seeded[0];
        const included = seeded[1];
        await page.goto(`${filterUrl('notEquals', fieldValue(excluded))}&q=${encodeURIComponent(excluded.poNumber)}`);
        await expect(row(page, excluded.poTitle)).toHaveCount(0);

        await page.goto(`${filterUrl('notEquals', fieldValue(excluded))}&q=${encodeURIComponent(included.poNumber)}`);
        await expect(row(page, included.poTitle)).toBeVisible();
      });

      test('in', async ({ page }) => {
        await page.goto(filterUrl('in', fieldValue(seeded[0]), fieldValue(seeded[1])));
        await expect(row(page, seeded[0].poTitle)).toBeVisible();
        await expect(row(page, seeded[1].poTitle)).toBeVisible();
      });

      test('notIn', async ({ page }) => {
        const excluded = seeded[0];
        const included = seeded[1];
        await page.goto(`${filterUrl('notIn', fieldValue(excluded))}&q=${encodeURIComponent(excluded.poNumber)}`);
        await expect(row(page, excluded.poTitle)).toHaveCount(0);

        await page.goto(`${filterUrl('notIn', fieldValue(excluded))}&q=${encodeURIComponent(included.poNumber)}`);
        await expect(row(page, included.poTitle)).toBeVisible();
      });

      test('contains', async ({ page }) => {
        const marker = seeded[0];
        await page.goto(filterUrl('contains', fieldValue(marker)));
        await expect(row(page, marker.poTitle)).toBeVisible();
        await expect(row(page, seeded[1].poTitle)).toHaveCount(0);
      });

      test('doesNotContain', async ({ page }) => {
        const excluded = seeded[0];
        const included = seeded[1];
        await page.goto(`${filterUrl('doesNotContain', fieldValue(excluded))}&q=${encodeURIComponent(excluded.poNumber)}`);
        await expect(row(page, excluded.poTitle)).toHaveCount(0);

        await page.goto(`${filterUrl('doesNotContain', fieldValue(excluded))}&q=${encodeURIComponent(included.poNumber)}`);
        await expect(row(page, included.poTitle)).toBeVisible();
      });

      test('specified=true includes seeded rows', async ({ page }) => {
        const marker = seeded[0];
        await page.goto(`${filterUrl('specified', 'true')}&q=${encodeURIComponent(marker.poNumber)}`);
        await expect(row(page, marker.poTitle)).toBeVisible();
      });

      test('specified=false excludes seeded rows', async ({ page }) => {
        const marker = seeded[0];
        await page.goto(`${filterUrl('specified', 'false')}&q=${encodeURIComponent(marker.poNumber)}`);
        await expect(row(page, marker.poTitle)).toHaveCount(0);
      });
    });
  }

  test('anonymous users can open purchase order details', async ({ page }) => {
    const marker = seeded[0];
    await page.goto(`/purchase-order?q=${encodeURIComponent(marker.poNumber)}`);
    await expect(page.getByText(marker.poTitle)).toBeVisible();
    await page.getByRole('link', { name: marker.poNumber }).click();
    await expect(page.getByTestId('purchaseOrderDetailsHeading')).toBeVisible();
    await expect(page.getByText(marker.poTitle)).toBeVisible();
  });

  test('advanced search filters by agency name, acronym, or code', async ({ page }) => {
    const match = seeded[0];
    const other = seeded[1];
    await page.goto('/purchase-order');
    await expectTypeaheadOption(page, 'agencyFilter', match.agencyName.slice(4), match.agencyAcronym);
    await expectTypeaheadOption(page, 'agencyFilter', match.agencyAcronym, match.agencyAcronym);
    await selectTypeaheadOption(page, 'agencyFilter', match.agencyCode, match.agencyAcronym);

    const listResponse = waitForEntityListResponse(page, '/api/purchase-orders');
    await page.getByTestId('searchButton').click();
    await listResponse;

    await expect(page).toHaveURL(new RegExp(`agencyAcronym\\.in=${match.agencyAcronym}`));
    await expect(page.locator('tr[data-cy="entityTable"]', { hasText: match.poTitle })).toBeVisible();
    await expect(page.locator('tr[data-cy="entityTable"]', { hasText: other.poTitle })).toHaveCount(0);
  });

  test('advanced search filters by multiple agencies', async ({ page }) => {
    await page.goto('/purchase-order');
    await selectTypeaheadOption(page, 'agencyFilter', seeded[0].agencyAcronym, seeded[0].agencyAcronym);
    await selectTypeaheadOption(page, 'agencyFilter', seeded[1].agencyAcronym, seeded[1].agencyAcronym);

    const listResponse = waitForEntityListResponse(page, '/api/purchase-orders');
    await page.getByTestId('searchButton').click();
    await listResponse;

    await expect(page.locator('tr[data-cy="entityTable"]', { hasText: seeded[0].poTitle })).toBeVisible();
    await expect(page.locator('tr[data-cy="entityTable"]', { hasText: seeded[1].poTitle })).toBeVisible();
  });

  test('advanced search filters by supplier', async ({ page }) => {
    const match = seeded[0];
    const other = seeded[1];
    await page.goto('/purchase-order');
    await selectTypeaheadOption(page, 'supplierFilter', match.supplier.slice(4), match.supplier);

    const listResponse = waitForEntityListResponse(page, '/api/purchase-orders');
    await page.getByTestId('searchButton').click();
    await listResponse;

    expect(new URL(page.url()).searchParams.getAll('supplier.in')).toContain(match.supplier);
    await expect(page.locator('tr[data-cy="entityTable"]', { hasText: match.poTitle })).toBeVisible();
    await expect(page.locator('tr[data-cy="entityTable"]', { hasText: other.poTitle })).toHaveCount(0);
  });

  test('advanced search validates inverted ordered date ranges', async ({ page }) => {
    await page.goto(
      '/purchase-order?orderedDate.greaterThanOrEqual=2025-12-31T00:00:00.000Z&orderedDate.lessThanOrEqual=2025-01-01T00:00:00.000Z',
    );
    await expect(page.getByTestId('orderedDateRangeValidationError')).toBeVisible();
  });

  test('authenticated user can create, edit, and delete a purchase order via UI', async ({ page }) => {
    const suffix = `${Date.now()}`;
    const poTitle = `UI Created Purchase Order ${suffix}`;
    const poNumber = `UI-PO-${suffix}`;
    const updatedTitle = `UI Updated Purchase Order ${suffix}`;

    await loginViaUI(page, USERS.admin.username, USERS.admin.password);
    await page.goto('/purchase-order');
    await page.getByTestId('entityCreateButton').click();
    await expect(page.getByTestId('PurchaseOrderCreateUpdateHeading')).toBeVisible();

    await fillPurchaseOrderForm(page, {
      poNumber,
      poTitle,
      supplier: `UI Supplier ${suffix}`,
      requisitionNumber: `UI-RQ-${suffix}`,
      poTotal: '25000',
    });
    await page.getByTestId('entityCreateSaveButton').click();
    await expect(page.getByTestId('PurchaseOrderHeading')).toBeVisible();

    await page.getByTestId('searchInput').fill(poNumber);
    await page.getByTestId('searchButton').click();
    await expect(page.getByText(poTitle)).toBeVisible();

    await page.locator('tr', { hasText: poTitle }).getByTestId('entityEditButton').click();
    await page.getByTestId('poTitle').fill(updatedTitle);
    await page.getByTestId('entityCreateSaveButton').click();
    await expect(page.getByTestId('PurchaseOrderHeading')).toBeVisible();

    await page.getByTestId('searchInput').fill(poNumber);
    await page.getByTestId('searchButton').click();
    await expect(page.getByText(updatedTitle)).toBeVisible();

    await page.locator('tr', { hasText: updatedTitle }).getByTestId('entityDeleteButton').click();
    await page.getByTestId('entityConfirmDeleteButton').click();
    await page.getByTestId('searchInput').fill(poNumber);
    await page.getByTestId('searchButton').click();
    await expect(page.getByText(updatedTitle)).toHaveCount(0);
  });

  test('create form requires authentication', async ({ page }) => {
    await page.goto('/purchase-order/new');
    await expect(page).toHaveURL(/\/login/);
  });
});
