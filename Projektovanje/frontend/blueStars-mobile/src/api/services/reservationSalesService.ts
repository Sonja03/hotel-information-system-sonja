import axiosInstance from "@/src/api/axiosInstance";
import {
  BillSplit,
  CancellationQuote,
  ChargeCategory,
  ConfirmReservationGroupRequest,
  CreateReservationGroupRequest,
  CreateReservationOfferRequest,
  GroupRoomRequest,
  GuestEmail,
  PageResponse,
  ReservationCreateRequest,
  ReservationGroup,
  ReservationGroupQuote,
  ReservationOffer,
  ReservationOfferStatus,
  ReservationPayer,
  ReservationPayerRequest,
} from "@/src/types/types";
import { API_BASE_URL } from "@/src/util/apiConstants";

const groupsUrl = `${API_BASE_URL}/reservation-groups`;
const offersUrl = `${API_BASE_URL}/reservation-offers`;
const reservationUrl = (reservationId: number) => `${API_BASE_URL}/reservations/${reservationId}`;

export const reservationSalesQueryKeys = {
  groups: ["reservation-groups"] as const,
  group: (groupId: number) => ["reservation-groups", "detail", groupId] as const,
  groupQuote: (groupId: number, deposit: string) => ["reservation-groups", "quote", groupId, deposit] as const,
  offers: ["reservation-offers"] as const,
  offer: (offerId: number) => ["reservation-offers", "detail", offerId] as const,
  offerEmails: (offerId: number) => ["reservation-offers", "emails", offerId] as const,
  cancellationQuote: (reservationId: number, status: string) => ["reservation-cancellation", reservationId, status] as const,
  reservationEmails: (reservationId: number) => ["reservation-emails", reservationId] as const,
  payers: (reservationId: number) => ["reservation-payers", reservationId] as const,
  billSplit: (reservationId: number) => ["reservation-payers", "split", reservationId] as const,
};

export const reservationGroupService = {
  list: async (includeClosed: boolean) =>
    (await axiosInstance.get<ReservationGroup[]>(groupsUrl, { params: { includeClosed } })).data,
  find: async (groupId: number) => (await axiosInstance.get<ReservationGroup>(`${groupsUrl}/${groupId}`)).data,
  create: async (request: CreateReservationGroupRequest) =>
    (await axiosInstance.post<ReservationGroup>(groupsUrl, request)).data,
  addRoom: async ({ groupId, room }: { groupId: number; room: GroupRoomRequest }) =>
    (await axiosInstance.post<ReservationGroup>(`${groupsUrl}/${groupId}/rooms`, room)).data,
  removeRoom: async ({ groupId, groupRoomId }: { groupId: number; groupRoomId: number }) =>
    (await axiosInstance.delete<ReservationGroup>(`${groupsUrl}/${groupId}/rooms/${groupRoomId}`)).data,
  quote: async (groupId: number, depositPerRoom?: string) =>
    (await axiosInstance.get<ReservationGroupQuote>(`${groupsUrl}/${groupId}/quote`, {
      params: depositPerRoom ? { depositPerRoom } : {},
    })).data,
  confirm: async ({ groupId, request }: { groupId: number; request: ConfirmReservationGroupRequest }) =>
    (await axiosInstance.post<ReservationGroup>(`${groupsUrl}/${groupId}/confirm`, request)).data,
  release: async ({ groupId, reason }: { groupId: number; reason: string }) =>
    (await axiosInstance.post<ReservationGroup>(`${groupsUrl}/${groupId}/release`, { reason })).data,
};

export const reservationOfferService = {
  list: async (params: { query?: string; status?: ReservationOfferStatus; page: number; size: number }) =>
    (await axiosInstance.get<PageResponse<ReservationOffer>>(offersUrl, { params })).data,
  find: async (offerId: number) => (await axiosInstance.get<ReservationOffer>(`${offersUrl}/${offerId}`)).data,
  create: async (request: CreateReservationOfferRequest) =>
    (await axiosInstance.post<ReservationOffer>(offersUrl, request)).data,
  addOption: async ({ offerId, label, booking }: { offerId: number; label?: string; booking: ReservationCreateRequest }) =>
    (await axiosInstance.post<ReservationOffer>(`${offersUrl}/${offerId}/options`, { label, booking })).data,
  removeOption: async ({ offerId, optionId }: { offerId: number; optionId: number }) =>
    (await axiosInstance.delete<ReservationOffer>(`${offersUrl}/${offerId}/options/${optionId}`)).data,
  updateValidity: async ({ offerId, validUntil }: { offerId: number; validUntil: string }) =>
    (await axiosInstance.patch<ReservationOffer>(`${offersUrl}/${offerId}/validity`, { validUntil })).data,
  send: async (offerId: number) => (await axiosInstance.post<ReservationOffer>(`${offersUrl}/${offerId}/send`)).data,
  emails: async (offerId: number) => (await axiosInstance.get<GuestEmail[]>(`${offersUrl}/${offerId}/emails`)).data,
  accept: async ({ offerId, optionId }: { offerId: number; optionId: number }) =>
    (await axiosInstance.post<ReservationOffer>(`${offersUrl}/${offerId}/accept`, { optionId })).data,
  decline: async ({ offerId, reason }: { offerId: number; reason: string }) =>
    (await axiosInstance.post<ReservationOffer>(`${offersUrl}/${offerId}/decline`, { reason })).data,
};

export const reservationExtrasService = {
  cancellationQuote: async (reservationId: number, status: "CANCELLED" | "NO_SHOW") =>
    (await axiosInstance.get<CancellationQuote>(`${reservationUrl(reservationId)}/cancellation-quote`, {
      params: { status },
    })).data,
  sendConfirmation: async (reservationId: number) =>
    (await axiosInstance.post<GuestEmail>(`${reservationUrl(reservationId)}/confirmation-email`)).data,
  emails: async (reservationId: number) =>
    (await axiosInstance.get<GuestEmail[]>(`${reservationUrl(reservationId)}/emails`)).data,
  payers: async (reservationId: number) =>
    (await axiosInstance.get<ReservationPayer[]>(`${reservationUrl(reservationId)}/payers`)).data,
  addPayer: async ({ reservationId, request }: { reservationId: number; request: ReservationPayerRequest }) =>
    (await axiosInstance.post<ReservationPayer>(`${reservationUrl(reservationId)}/payers`, request)).data,
  removePayer: async ({ reservationId, payerId }: { reservationId: number; payerId: number }) =>
    axiosInstance.delete(`${reservationUrl(reservationId)}/payers/${payerId}`),
  assignCharges: async ({ reservationId, assignments }: {
    reservationId: number; assignments: Partial<Record<ChargeCategory, number>>;
  }) => (await axiosInstance.put<BillSplit>(`${reservationUrl(reservationId)}/charge-assignments`, { assignments })).data,
  billSplit: async (reservationId: number) =>
    (await axiosInstance.get<BillSplit>(`${reservationUrl(reservationId)}/bill-split`)).data,
};
