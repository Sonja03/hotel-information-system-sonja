import { createFileRoute } from '@tanstack/react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useState, type ReactNode } from 'react'
import { useForm, type RegisterOptions } from 'react-hook-form'
import { z } from 'zod'
import { useTranslation } from 'react-i18next'
import type { TFunction } from 'i18next'
import { apiGet, apiPost, apiPut } from '../../../lib/api/client'
import { errorMessage, errorViolations } from '../../../lib/api/errorMessage'
import { isApiError } from '../../../lib/api/errors'
import type {
  CancellationPolicyResponse,
  CatalogExtraService,
  CatalogPromotion,
  CatalogRatePlan,
  CatalogStayPackage,
  CatalogVoucher,
} from '../../../lib/api/types'
import { Page } from '../../../components/ui/Page'
import { Table, type Column } from '../../../components/ui/Table'
import { Button } from '../../../components/ui/Button'
import { Input } from '../../../components/ui/Input'
import { Textarea } from '../../../components/ui/Textarea'
import { Select } from '../../../components/ui/Select'
import { Field } from '../../../components/ui/Field'
import { Modal } from '../../../components/ui/Modal'
import { EmptyState } from '../../../components/ui/EmptyState'
import { ErrorState } from '../../../components/ui/ErrorState'
import { Spinner } from '../../../components/ui/Spinner'
import { Badge } from '../../../components/ui/Badge'

const TABS = ['ratePlans', 'stayPackages', 'extraServices', 'promotions', 'vouchers', 'policies'] as const
type Tab = (typeof TABS)[number]

const searchSchema = z.object({ tab: z.enum(TABS).optional().catch(undefined) })

export const Route = createFileRoute('/_app/catalog/')({
  validateSearch: (search) => searchSchema.parse(search),
  component: CatalogPage,
})

type FormValues = Record<string, string | boolean>

interface FieldDef {
  name: string
  label: string
  kind: 'text' | 'code' | 'textarea' | 'amount' | 'percent' | 'days' | 'select' | 'checkbox'
  options?: Array<{ value: string; label: string }>
  optional?: boolean
  /** Disabled when editing an item in this state (for example a used voucher). */
  locked?: (values: FormValues) => boolean
}

interface Section<T> {
  title: string
  create: string
  listKey: string
  listPath: string
  listQuery?: Record<string, string | boolean>
  savePath: (id: number | null) => string
  id: (row: T) => number
  columns: Array<Column<T>>
  fields: FieldDef[]
  defaults: FormValues
  toForm: (row: T) => FormValues
  toPayload: (values: FormValues) => unknown
  note?: string
  invalidate?: string[]
}

const money = (value: number | string) =>
  `${Number(value).toLocaleString('sr-Latn-BA', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} BAM`

const num = (value: string | boolean) => Number(String(value).replace(',', '.'))
const text = (value: string | boolean) => {
  const trimmed = String(value ?? '').trim()
  return trimmed === '' ? null : trimmed
}

function activeColumn<T extends { active: boolean }>(t: TFunction): Column<T> {
  return {
    key: 'active',
    header: t('common.active'),
    render: (row) => (
      <Badge tone={row.active ? 'green' : 'gray'}>{t(row.active ? 'common.active' : 'common.inactive')}</Badge>
    ),
  }
}

function useSections(t: TFunction, policies: CancellationPolicyResponse[]) {
  const board = ['ROOM_ONLY', 'BED_AND_BREAKFAST', 'HALF_BOARD', 'FULL_BOARD'].map((value) => ({
    value,
    label: t(`catalog.boardType.${value}`),
  }))
  const units = ['PER_STAY', 'PER_NIGHT'].map((value) => ({ value, label: t(`catalog.pricingUnit.${value}`) }))
  const discounts = ['PERCENT', 'FIXED'].map((value) => ({ value, label: t(`catalog.discountType.${value}`) }))
  const policyOptions = [
    { value: '', label: t('catalog.defaultPolicyOption') },
    ...policies.filter((p) => p.active).map((p) => ({ value: String(p.cancellationPolicyId), label: p.name })),
  ]
  const name: FieldDef = { name: 'name', label: t('catalog.name'), kind: 'text' }
  const description: FieldDef = { name: 'description', label: t('catalog.description'), kind: 'textarea', optional: true }
  const active: FieldDef = { name: 'active', label: t('common.active'), kind: 'checkbox' }

  const ratePlans: Section<CatalogRatePlan> = {
    title: t('catalog.tabs.ratePlans'),
    create: t('catalog.create.ratePlans'),
    listKey: 'catalog-rate-plans',
    listPath: '/catalog/rate-plans',
    savePath: (id) => (id == null ? '/catalog/rate-plans' : `/catalog/rate-plans/${id}`),
    id: (row) => row.ratePlanId,
    columns: [
      { key: 'name', header: t('catalog.name'), render: (row) => row.name },
      { key: 'board', header: t('catalog.boardTypeLabel'), render: (row) => t(`catalog.boardType.${row.boardType}`) },
      { key: 'supplement', header: t('catalog.supplement'), render: (row) => money(row.boardSupplementPerNight) },
      {
        key: 'policy',
        header: t('catalog.policy'),
        render: (row) => row.cancellationPolicyName ?? t('catalog.defaultPolicyOption'),
      },
      activeColumn(t),
    ],
    fields: [
      name,
      { name: 'boardType', label: t('catalog.boardTypeLabel'), kind: 'select', options: board },
      { name: 'boardSupplementPerNight', label: t('catalog.supplement'), kind: 'amount' },
      { name: 'cancellationPolicyId', label: t('catalog.policy'), kind: 'select', options: policyOptions, optional: true },
      active,
    ],
    defaults: { name: '', boardType: 'ROOM_ONLY', boardSupplementPerNight: '0', cancellationPolicyId: '', active: true },
    toForm: (row) => ({
      name: row.name,
      boardType: row.boardType,
      boardSupplementPerNight: String(row.boardSupplementPerNight),
      cancellationPolicyId: row.cancellationPolicyId == null ? '' : String(row.cancellationPolicyId),
      active: row.active,
    }),
    toPayload: (v) => ({
      name: String(v.name).trim(),
      boardType: v.boardType,
      boardSupplementPerNight: num(v.boardSupplementPerNight),
      cancellationPolicyId: v.cancellationPolicyId ? Number(v.cancellationPolicyId) : null,
      active: Boolean(v.active),
    }),
    note: t('catalog.notes.snapshot'),
    invalidate: ['booking-catalog'],
  }

  const stayPackages: Section<CatalogStayPackage> = {
    title: t('catalog.tabs.stayPackages'),
    create: t('catalog.create.stayPackages'),
    listKey: 'catalog-stay-packages',
    listPath: '/catalog/stay-packages',
    savePath: (id) => (id == null ? '/catalog/stay-packages' : `/catalog/stay-packages/${id}`),
    id: (row) => row.stayPackageId,
    columns: [
      { key: 'name', header: t('catalog.name'), render: (row) => row.name },
      { key: 'description', header: t('catalog.description'), render: (row) => row.description || '—' },
      { key: 'price', header: t('catalog.price'), render: (row) => money(row.price) },
      activeColumn(t),
    ],
    fields: [name, description, { name: 'price', label: t('catalog.price'), kind: 'amount' }, active],
    defaults: { name: '', description: '', price: '', active: true },
    toForm: (row) => ({ name: row.name, description: row.description ?? '', price: String(row.price), active: row.active }),
    toPayload: (v) => ({ name: String(v.name).trim(), description: text(v.description), price: num(v.price), active: Boolean(v.active) }),
    note: t('catalog.notes.snapshot'),
    invalidate: ['booking-catalog'],
  }

  const extraServices: Section<CatalogExtraService> = {
    title: t('catalog.tabs.extraServices'),
    create: t('catalog.create.extraServices'),
    listKey: 'catalog-extra-services',
    listPath: '/catalog/extra-services',
    savePath: (id) => (id == null ? '/catalog/extra-services' : `/catalog/extra-services/${id}`),
    id: (row) => row.extraServiceId,
    columns: [
      { key: 'name', header: t('catalog.name'), render: (row) => row.name },
      { key: 'price', header: t('catalog.price'), render: (row) => money(row.price) },
      { key: 'unit', header: t('catalog.pricingUnitLabel'), render: (row) => t(`catalog.pricingUnit.${row.pricingUnit}`) },
      activeColumn(t),
    ],
    fields: [
      name,
      description,
      { name: 'price', label: t('catalog.price'), kind: 'amount' },
      { name: 'pricingUnit', label: t('catalog.pricingUnitLabel'), kind: 'select', options: units },
      active,
    ],
    defaults: { name: '', description: '', price: '', pricingUnit: 'PER_STAY', active: true },
    toForm: (row) => ({
      name: row.name,
      description: row.description ?? '',
      price: String(row.price),
      pricingUnit: row.pricingUnit,
      active: row.active,
    }),
    toPayload: (v) => ({
      name: String(v.name).trim(),
      description: text(v.description),
      price: num(v.price),
      pricingUnit: v.pricingUnit,
      active: Boolean(v.active),
    }),
    note: t('catalog.notes.snapshot'),
    invalidate: ['booking-catalog'],
  }

  const promotions: Section<CatalogPromotion> = {
    title: t('catalog.tabs.promotions'),
    create: t('catalog.create.promotions'),
    listKey: 'catalog-promotions',
    listPath: '/catalog/promotions',
    savePath: (id) => (id == null ? '/catalog/promotions' : `/catalog/promotions/${id}`),
    id: (row) => row.promotionId,
    columns: [
      { key: 'code', header: t('catalog.code'), render: (row) => <span className="font-mono">{row.code}</span> },
      {
        key: 'value',
        header: t('catalog.discount'),
        render: (row) => (row.discountType === 'PERCENT' ? `${Number(row.value)} %` : money(row.value)),
      },
      activeColumn(t),
    ],
    fields: [
      { name: 'code', label: t('catalog.code'), kind: 'code' },
      { name: 'discountType', label: t('catalog.discountTypeLabel'), kind: 'select', options: discounts },
      { name: 'value', label: t('catalog.discount'), kind: 'amount' },
      active,
    ],
    defaults: { code: '', discountType: 'PERCENT', value: '', active: true },
    toForm: (row) => ({ code: row.code, discountType: row.discountType, value: String(row.value), active: row.active }),
    toPayload: (v) => ({ code: String(v.code).trim(), discountType: v.discountType, value: num(v.value), active: Boolean(v.active) }),
    note: t('catalog.notes.codes'),
  }

  const vouchers: Section<CatalogVoucher> = {
    title: t('catalog.tabs.vouchers'),
    create: t('catalog.create.vouchers'),
    listKey: 'catalog-vouchers',
    listPath: '/catalog/vouchers',
    savePath: (id) => (id == null ? '/catalog/vouchers' : `/catalog/vouchers/${id}`),
    id: (row) => row.voucherId,
    columns: [
      { key: 'code', header: t('catalog.code'), render: (row) => <span className="font-mono">{row.code}</span> },
      { key: 'amount', header: t('catalog.amount'), render: (row) => money(row.amount) },
      {
        key: 'used',
        header: t('catalog.used'),
        render: (row) =>
          row.redeemedReservationId == null ? (
            '—'
          ) : (
            <Badge tone="blue">{t('catalog.usedOn', { id: row.redeemedReservationId })}</Badge>
          ),
      },
      activeColumn(t),
    ],
    fields: [
      { name: 'code', label: t('catalog.code'), kind: 'code', locked: (v) => v.used === true },
      { name: 'amount', label: t('catalog.amount'), kind: 'amount', locked: (v) => v.used === true },
      active,
    ],
    defaults: { code: '', amount: '', active: true, used: false },
    toForm: (row) => ({
      code: row.code,
      amount: String(row.amount),
      active: row.active,
      used: row.redeemedReservationId != null,
    }),
    toPayload: (v) => ({ code: String(v.code).trim(), amount: num(v.amount), active: Boolean(v.active) }),
    note: t('catalog.notes.vouchers'),
  }

  const policySection: Section<CancellationPolicyResponse> = {
    title: t('catalog.tabs.policies'),
    create: t('catalog.create.policies'),
    listKey: 'catalog-policies',
    listPath: '/cancellation-policies',
    listQuery: { includeInactive: true },
    savePath: (id) => (id == null ? '/cancellation-policies' : `/cancellation-policies/${id}`),
    id: (row) => row.cancellationPolicyId,
    columns: [
      {
        key: 'name',
        header: t('catalog.name'),
        render: (row) => (
          <span className="flex items-center gap-2">
            {row.name}
            {row.defaultPolicy ? <Badge tone="blue">{t('catalog.defaultBadge')}</Badge> : null}
          </span>
        ),
      },
      {
        key: 'terms',
        header: t('catalog.terms'),
        render: (row) =>
          row.nonRefundable
            ? t('catalog.nonRefundableTerms', { noShow: Number(row.noShowPercent) })
            : t('catalog.policyTerms', {
                days: row.freeCancellationDays,
                late: Number(row.lateCancellationPercent),
                noShow: Number(row.noShowPercent),
              }),
      },
      activeColumn(t),
    ],
    fields: [
      name,
      description,
      { name: 'freeCancellationDays', label: t('catalog.freeDays'), kind: 'days', locked: (v) => v.nonRefundable === true },
      { name: 'lateCancellationPercent', label: t('catalog.latePercent'), kind: 'percent', locked: (v) => v.nonRefundable === true },
      { name: 'noShowPercent', label: t('catalog.noShowPercent'), kind: 'percent' },
      { name: 'nonRefundable', label: t('catalog.nonRefundable'), kind: 'checkbox' },
      { name: 'defaultPolicy', label: t('catalog.defaultPolicy'), kind: 'checkbox' },
      active,
    ],
    defaults: {
      name: '',
      description: '',
      freeCancellationDays: '7',
      lateCancellationPercent: '50',
      noShowPercent: '100',
      nonRefundable: false,
      defaultPolicy: false,
      active: true,
    },
    toForm: (row) => ({
      name: row.name,
      description: row.description ?? '',
      freeCancellationDays: String(row.freeCancellationDays),
      lateCancellationPercent: String(row.lateCancellationPercent),
      noShowPercent: String(row.noShowPercent),
      nonRefundable: row.nonRefundable,
      defaultPolicy: row.defaultPolicy,
      active: row.active,
    }),
    toPayload: (v) => ({
      name: String(v.name).trim(),
      description: text(v.description),
      freeCancellationDays: num(v.freeCancellationDays),
      lateCancellationPercent: num(v.lateCancellationPercent),
      noShowPercent: num(v.noShowPercent),
      nonRefundable: Boolean(v.nonRefundable),
      defaultPolicy: Boolean(v.defaultPolicy),
      active: Boolean(v.active),
    }),
    note: t('catalog.notes.policies'),
    invalidate: ['booking-catalog', 'catalog-rate-plans'],
  }

  return { ratePlans, stayPackages, extraServices, promotions, vouchers, policies: policySection } as Record<
    Tab,
    Section<any>
  >
}

function CatalogPage() {
  const { t } = useTranslation()
  const navigate = Route.useNavigate()
  const tab: Tab = Route.useSearch().tab ?? 'ratePlans'
  const policies = useQuery({
    queryKey: ['catalog-policies', { includeInactive: true }],
    queryFn: () => apiGet<CancellationPolicyResponse[]>('/cancellation-policies', { includeInactive: true }),
  })
  const sections = useSections(t, policies.data ?? [])

  return (
    <Page title={t('catalog.title')}>
      <p className="text-sm text-gray-600">{t('catalog.subtitle')}</p>
      <div role="tablist" className="-mx-4 flex gap-1 overflow-x-auto border-b border-gray-200 px-4 md:mx-0 md:flex-wrap md:px-0">
        {TABS.map((key) => (
          <button
            key={key}
            role="tab"
            type="button"
            aria-selected={tab === key}
            onClick={() => void navigate({ search: { tab: key } })}
            className={`-mb-px shrink-0 whitespace-nowrap border-b-2 px-3 py-2.5 text-sm font-medium ${
              tab === key ? 'border-blue-600 text-blue-700' : 'border-transparent text-gray-600 hover:text-gray-900'
            }`}
          >
            {t(`catalog.tabs.${key}`)}
          </button>
        ))}
      </div>
      <SectionView key={tab} section={sections[tab]} />
    </Page>
  )
}

function SectionView<T>({ section }: { section: Section<T> }) {
  const { t } = useTranslation()
  const [editing, setEditing] = useState<T | null>(null)
  const [creating, setCreating] = useState(false)
  const list = useQuery({
    queryKey: section.listQuery ? [section.listKey, section.listQuery] : [section.listKey],
    queryFn: () => apiGet<T[]>(section.listPath, section.listQuery),
  })

  const columns = useMemo<Array<Column<T>>>(
    () => [
      ...section.columns,
      {
        key: 'actions',
        header: t('common.actions'),
        render: (row) => (
          <Button variant="ghost" onClick={() => setEditing(row)}>
            {t('common.edit')}
          </Button>
        ),
      },
    ],
    [section, t],
  )

  let body: ReactNode = null
  if (list.isLoading) {
    body = (
      <div className="flex justify-center py-16">
        <Spinner className="h-8 w-8 text-blue-600" />
      </div>
    )
  } else if (list.error) {
    body = (
      <ErrorState
        message={errorMessage(list.error, t)}
        action={
          <Button variant="secondary" onClick={() => list.refetch()}>
            {t('common.retry')}
          </Button>
        }
      />
    )
  } else if (list.data && list.data.length === 0) {
    body = <EmptyState message={t('common.noResults')} />
  } else if (list.data) {
    const [first, ...rest] = section.columns
    body = (
      <>
        <div className="hidden md:block">
          <Table columns={columns} rows={list.data} rowKey={section.id} />
        </div>
        {/* On a phone each item is a card, so the edit action never scrolls out of view. */}
        <ul className="space-y-3 md:hidden">
          {list.data.map((row) => (
            <li key={section.id(row)} className="rounded-lg border border-gray-200 bg-white p-4">
              <div className="flex items-start justify-between gap-3">
                <div className="min-w-0 text-base font-semibold text-gray-900">{first.render(row)}</div>
                <Button variant="secondary" onClick={() => setEditing(row)}>
                  {t('common.edit')}
                </Button>
              </div>
              <dl className="mt-3 space-y-1.5 text-sm">
                {rest.map((column) => (
                  <div key={column.key} className="flex justify-between gap-4">
                    <dt className="text-gray-500">{column.header}</dt>
                    <dd className="text-right text-gray-900">{column.render(row)}</dd>
                  </div>
                ))}
              </dl>
            </li>
          ))}
        </ul>
      </>
    )
  }

  return (
    <section className="space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-3">
        {section.note ? <p className="max-w-2xl text-sm text-gray-500">{section.note}</p> : <span />}
        <Button className="w-full md:w-auto" onClick={() => setCreating(true)}>{section.create}</Button>
      </div>
      {body}
      {creating || editing !== null ? (
        <ItemModal
          section={section}
          initial={editing}
          onClose={() => {
            setCreating(false)
            setEditing(null)
          }}
        />
      ) : null}
    </section>
  )
}

/** Business-rule conflicts from the catalogue endpoints, shown in the manager's language. */
const CONFLICTS: Array<[RegExp, string]> = [
  [/already exists/i, 'catalog.errors.duplicate'],
  [/used voucher/i, 'catalog.errors.usedVoucher'],
  [/at least one tariff/i, 'catalog.errors.lastTariff'],
  [/another default policy|default cancellation policy must be active/i, 'catalog.errors.defaultPolicy'],
  [/inactive cancellation policy/i, 'catalog.errors.inactivePolicy'],
]

function catalogError(error: unknown, t: TFunction): string {
  if (isApiError(error)) {
    const match = CONFLICTS.find(([pattern]) => pattern.test(error.message ?? ''))
    if (match) return t(match[1])
  }
  return errorMessage(error, t)
}

function rulesFor(field: FieldDef, t: TFunction): RegisterOptions<FormValues, string> {
  const required = field.optional || field.kind === 'checkbox' ? undefined : t('catalog.validation.required')
  const isNumber = (min: number, max: number | null, inclusiveMin: boolean, message: string) => ({
    validate: (value: string | boolean) => {
      if (String(value).trim() === '') return field.optional ? true : t('catalog.validation.required')
      const n = num(value)
      if (Number.isNaN(n)) return t('catalog.validation.number')
      if ((inclusiveMin ? n < min : n <= min) || (max != null && n > max)) return message
      return true
    },
  })
  switch (field.kind) {
    case 'amount':
      if (field.name === 'value') {
        return {
          validate: (value: string | boolean, all: FormValues) => {
            const base = isNumber(0, null, false, t('catalog.validation.amount')).validate(value)
            if (base !== true) return base
            return all.discountType === 'PERCENT' && num(value) > 100 ? t('catalog.validation.percent') : true
          },
        }
      }
      return isNumber(0, null, field.name === 'boardSupplementPerNight' || field.name === 'price', t('catalog.validation.amount'))
    case 'percent':
      return isNumber(0, 100, true, t('catalog.validation.percent'))
    case 'days':
      return isNumber(0, 365, true, t('catalog.validation.days'))
    case 'code':
      return {
        required,
        maxLength: { value: 40, message: t('catalog.validation.tooLong', { max: 40 }) },
        pattern: { value: /^[A-Za-z0-9_-]+$/, message: t('catalog.validation.code') },
      }
    case 'text':
      return { required, maxLength: { value: 80, message: t('catalog.validation.tooLong', { max: 80 }) } }
    case 'textarea':
      return { maxLength: { value: 300, message: t('catalog.validation.tooLong', { max: 300 }) } }
    default:
      return {}
  }
}

function ItemModal<T>({ section, initial, onClose }: { section: Section<T>; initial: T | null; onClose: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const form = useForm<FormValues>({ defaultValues: initial ? section.toForm(initial) : section.defaults })
  const values = form.watch()

  const mutation = useMutation({
    mutationFn: (formValues: FormValues) => {
      const id = initial ? section.id(initial) : null
      const payload = section.toPayload(formValues)
      return id == null ? apiPost(section.savePath(null), payload) : apiPut(section.savePath(id), payload)
    },
    onSuccess: () => {
      for (const key of [section.listKey, ...(section.invalidate ?? [])]) {
        void queryClient.invalidateQueries({ queryKey: [key] })
      }
      onClose()
    },
  })

  const violations = errorViolations(mutation.error)
  const { errors, isSubmitting } = form.formState

  return (
    <Modal open title={initial ? t('catalog.editTitle', { section: section.title }) : section.create} onClose={onClose}>
      <form className="space-y-4" onSubmit={form.handleSubmit((v) => mutation.mutate(v))} noValidate>
        {section.fields.map((field) => {
          const id = `catalog-${field.name}`
          const disabled = Boolean(field.locked?.(values))
          const error = errors[field.name]?.message as string | undefined
          if (field.kind === 'checkbox') {
            return (
              <label key={field.name} className="flex items-center gap-2 text-sm text-gray-700">
                <input type="checkbox" {...form.register(field.name)} className="rounded border-gray-300" />
                {field.label}
              </label>
            )
          }
          return (
            <Field key={field.name} label={field.label} htmlFor={id} error={error}>
              {field.kind === 'select' ? (
                <Select id={id} disabled={disabled} {...form.register(field.name, rulesFor(field, t))}>
                  {field.options?.map((option) => (
                    <option key={option.value} value={option.value}>
                      {option.label}
                    </option>
                  ))}
                </Select>
              ) : field.kind === 'textarea' ? (
                <Textarea id={id} rows={3} {...form.register(field.name, rulesFor(field, t))} />
              ) : (
                <Input
                  id={id}
                  disabled={disabled}
                  inputMode={field.kind === 'text' || field.kind === 'code' ? undefined : 'decimal'}
                  {...form.register(field.name, disabled ? {} : rulesFor(field, t))}
                />
              )}
            </Field>
          )
        })}
        {values.used === true ? <p className="text-sm text-amber-700">{t('catalog.notes.usedVoucher')}</p> : null}
        {values.nonRefundable === true ? (
          <p className="text-sm text-amber-700">{t('catalog.notes.nonRefundable')}</p>
        ) : null}

        {mutation.error ? (
          <div className="rounded-md bg-red-50 p-3 text-sm text-red-700">
            <p>{catalogError(mutation.error, t)}</p>
            {violations.length > 0 ? (
              <ul className="mt-1 list-disc pl-5">
                {violations.map((v) => (
                  <li key={v.field}>
                    {v.field}: {v.message}
                  </li>
                ))}
              </ul>
            ) : null}
          </div>
        ) : null}

        <div className="flex justify-end gap-2">
          <Button type="button" variant="secondary" onClick={onClose} disabled={isSubmitting || mutation.isPending}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" loading={mutation.isPending}>
            {t('common.save')}
          </Button>
        </div>
      </form>
    </Modal>
  )
}
